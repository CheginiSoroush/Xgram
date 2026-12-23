package com.xgram.core.plugins

enum class ScopeMatch {
    EXACT,
    DOMAIN,
    NAMESPACE,
}

data class Grant(val name: String, val scopes: List<String>)

class PluginPermissions private constructor(private val grants: List<Grant>) {
    private val byName: Map<String, List<Grant>> = grants.groupBy { it.name }

    val grantedApis: Set<String> = byName.keys

    private val unscopedApis: Set<String> =
        byName.filterValues { list -> list.any { it.scopes.isEmpty() } }.keys

    fun has(name: String): Boolean = grantedApis.contains(name)

    fun toPairs(): List<String> = grants.flatMap { grant ->
        if (grant.scopes.isEmpty()) listOf(grant.name, "") else grant.scopes.flatMap { listOf(grant.name, it) }
    }

    fun allows(name: String, target: String, match: ScopeMatch): Boolean {
        if (unscopedApis.contains(name)) return true
        val matching = byName[name] ?: return false
        return matching.any { g -> g.scopes.any { scopeMatches(it, target, match) } }
    }

    companion object {
        fun parse(tokens: List<String>): PluginPermissions =
            PluginPermissions(tokens.mapNotNull { parseGrant(it) })

        fun parseGrant(token: String): Grant? {
            val t = token.trim()
            if (t.isEmpty()) return null
            val open = t.indexOf('(')
            if (open < 0) return Grant(t, emptyList())
            val name = t.substring(0, open).trim()
            if (name.isEmpty()) return null
            if (!t.endsWith(")")) return null
            if (t.substring(open + 1, t.length - 1).split(',').all { it.isBlank() }) return null
            val scopes = t.substring(open + 1, t.length - 1)
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                // an address literal scope is stored canonical: native targets arrive as std's
                // `Ipv6Addr` form, and a padded spelling would be a grantable-but-never-matching token.
                // Garbage that fails to canonicalize is kept raw so the install-time validator names it
                .map { scope -> if (scope.contains(':')) EgressPolicy.canonicalIpv6(scope) ?: scope else scope }
            return Grant(name, scopes)
        }

        /** A malformed scope must not become an unscoped grant. */
        fun isMalformed(token: String): Boolean {
            val t = token.trim()
            if (t.isEmpty()) return false
            val open = t.indexOf('(')
            if (open < 0) return false
            if (t.substring(0, open).trim().isEmpty()) return true
            if (!t.endsWith(")")) return true
            return t.substring(open + 1, t.length - 1).split(',').all { it.isBlank() }
        }

        private val IPV4_LITERAL = Regex("""\d{1,3}(\.\d{1,3}){3}""")

        private fun scopeMatches(scope: String, target: String, match: ScopeMatch): Boolean = when (match) {
            ScopeMatch.EXACT -> scope == target
            ScopeMatch.DOMAIN -> if (target.contains(':')) {
                // an address literal target matches exactly: the suffix rule would let a domain-shaped
                // scope like `2.3.4` cover `::ffff:1.2.3.4`, whose last characters are literally `.2.3.4`
                target.equals(scope, ignoreCase = true)
            } else if (IPV4_LITERAL.matches(target)) {
                // a dotted-quad target is an address literal too: the suffix rule would let a domain-shaped
                // scope like `2.3.4` cover `1.2.3.4`, the plain spelling of the same bypass the ':' branch blocks
                target.equals(scope, ignoreCase = true)
            } else {
                target.equals(scope, ignoreCase = true) ||
                    target.endsWith(".$scope", ignoreCase = true)
            }
            ScopeMatch.NAMESPACE -> when {
                scope == "*" -> true
                scope.endsWith(".*") -> target.startsWith(scope.dropLast(1))
                else -> scope == target
            }
        }
    }
}
