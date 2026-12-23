package com.xgram.core.plugins

/**
 * Lightweight static usage scan over plugin source before install. Cross-checks what the code
 * actually calls (xg.* sites and their first string argument) against the manifest's declared
 * grants, so the install sheet can show undeclared usage that the runtime would deny, takeover
 * RPC methods, and suspicious constructs. Complements ObfuscationDetector; this is advisory,
 * the runtime grant gate stays the security boundary.
 */
object UsageScanner {

    enum class Kind { UNDECLARED_API, UNDECLARED_DOMAIN, TAKEOVER_RPC, UNSAFE_API, SUSPICIOUS_CODE }

    class Finding(val kind: Kind, val detail: String)

    class Report(val findings: List<Finding>, val apisUsed: Set<String>)

    private val CALL_SITE = Regex("""\bxg\.([A-Za-z][\w.]*)\s*\(""")
    private val GLOBAL_FETCH = Regex("""(?<![\w.$])fetch\s*\(""")
    private val DB_HANDLE = Regex("""(?<![\w.$])db\.(prepare|query|run|exec)\s*\(""")
    private val CODE_SUSPICIOUS = Regex("""\b(eval\s*\(|new\s+Function\s*\()""")
    private val METHOD_LITERAL = Regex("""[\w.]{1,80}""")

    // xg.* members that never need a grant; anything else mapped below is checked
    private val UNGRANTED_PREFIXES = setOf(
        "ui", "icons", "settings", "strings", "i18n", "utils", "log", "runtime", "events",
    )

    private val API_TO_GRANT: Map<String, String> = buildMap {
        for (name in GrantCatalog.names) put(name, name)
        put("clipboard", "clipboard.write")
        put("updates", "onUpdate")
    }

    fun scan(source: String, grants: List<String>): Report {
        val permissions = PluginPermissions.parse(grants)
        val literals = JsLiterals.find(source)
        val code = JsLiterals.stripStringsAndComments(source)

        val apis = LinkedHashSet<String>()
        val undeclared = LinkedHashSet<String>()
        val unsafeUsed = LinkedHashSet<String>()
        val methods = LinkedHashSet<String>()
        var suspicious = false

        fun mark(grantName: String) {
            apis.add(grantName)
            if (grantName.startsWith("unsafe.")) unsafeUsed.add(grantName)
            if (!permissions.has(grantName)) undeclared.add(grantName)
        }

        // xgram: call sites are matched over the source with literal/comment spans skipped. The
        // stripped code cannot be used for the method extraction afterwards, because the strip
        // deletes string contents (only the quotes survive), so the firstLiteralAfter search over
        // it could never match and TAKEOVER_RPC findings were dead. Matching the source keeps the
        // same result set (a literal's interior is the only text the strip removes, and no match
        // of this pattern can sit inside one), with the call site already in source coordinates.
        for (m in CALL_SITE.findAll(source)) {
            if (literals.any { m.range.first >= it.start && m.range.first < it.end }) continue
            val member = m.groupValues[1]
            if (UNGRANTED_PREFIXES.any { member == it || member.startsWith("$it.") }) continue
            // xgram: the namespace fallback keys every clipboard call to clipboard.write; a plugin
            // that only reads got flagged as writing. Reads resolve to their own grant first.
            val grantName = API_TO_GRANT[member]
                ?: member.takeIf { it.startsWith("clipboard.read") }?.let { "clipboard.read" }
                ?: API_TO_GRANT[member.substringBefore('.')]
                ?: member.takeIf { GrantCatalog.findEntry(it) != null }
            if (grantName != null) {
                mark(grantName)
                if (grantName == "invokeRpc" || grantName == "unsafe.invokeRaw") {
                    // the RPC method is the first quoted word/dot literal after the call site, in the
                    // same window the stripped-code search used (now measured on the source)
                    literals.asSequence()
                        .filter { !it.isComment && it.start > m.range.last && it.start - m.range.last < 200 }
                        .firstOrNull { METHOD_LITERAL.matches(source.substring(it.start, it.end)) }
                        ?.let { methods.add(source.substring(it.start, it.end)) }
                }
            }
        }
        if (GLOBAL_FETCH.containsMatchIn(code)) mark("fetch")
        if (DB_HANDLE.containsMatchIn(code)) mark("sqlite")
        if (CODE_SUSPICIOUS.containsMatchIn(code)) suspicious = true

        val findings = ArrayList<Finding>()
        for (api in undeclared.sorted()) {
            findings.add(Finding(Kind.UNDECLARED_API, api))
        }
        if (permissions.has("fetch")) {
            val fetchScopes = grants.mapNotNull { t ->
                PluginPermissions.parseGrant(t)?.takeIf { it.name == "fetch" }
            }.flatMap { it.scopes }
            if (fetchScopes.isNotEmpty()) {
                val hosts = LinkedHashSet<String>()
                for (literal in literals) {
                    if (literal.isComment) continue
                    hostOf(source.substring(literal.start, literal.end))?.let { hosts.add(it) }
                }
                for (host in hosts.sorted()) {
                    if (!permissions.allows("fetch", host, ScopeMatch.DOMAIN)) {
                        findings.add(Finding(Kind.UNDECLARED_DOMAIN, host))
                    }
                }
            }
        }
        for (method in methods.sorted()) {
            if (GrantCatalog.isTakeoverMethod(method) && !permissions.has("unsafe.disableApiFiltering")) {
                findings.add(Finding(Kind.TAKEOVER_RPC, method))
            }
        }
        for (api in unsafeUsed.sorted()) {
            findings.add(Finding(Kind.UNSAFE_API, api))
        }
        if (suspicious) {
            findings.add(Finding(Kind.SUSPICIOUS_CODE, "eval/Function"))
        }
        return Report(findings, apis)
    }

    private fun hostOf(value: String): String? {
        val t = value.trim().trim('"', '\'', '`')
        if (t.isEmpty() || t.length > 200) return null
        if (!t.startsWith("http://") && !t.startsWith("https://") && !t.startsWith("ws://") && !t.startsWith("wss://")) return null
        // after the authority: take the host side of a userinfo part, not the userinfo itself
        val host = t.substringAfter("://").substringBefore('/').substringAfterLast('@').substringBefore(':')
        if (host.isEmpty() || !GrantCatalog.isDomain(host)) return null
        return host.lowercase()
    }
}
