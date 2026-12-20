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

        for (m in CALL_SITE.findAll(code)) {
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
                    firstLiteralAfter(code, m.range.last)?.let { methods.add(it) }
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

    private fun firstLiteralAfter(code: String, from: Int): String? {
        val tail = code.substring(from.coerceAtMost(code.length)).take(120)
        return Regex("""["'`]([\w.]{1,80})["'`]""").find(tail)?.groupValues?.get(1)
    }

    private fun hostOf(value: String): String? {
        val t = value.trim().trim('"', '\'', '`')
        if (t.isEmpty() || t.length > 200) return null
        if (!t.startsWith("http://") && !t.startsWith("https://") && !t.startsWith("ws://") && !t.startsWith("wss://")) return null
        val host = t.substringAfter("://").substringBefore('/').substringBefore('@').substringBefore(':')
        if (host.isEmpty() || !GrantCatalog.isDomain(host)) return null
        return host.lowercase()
    }
}
