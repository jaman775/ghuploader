package com.gituploader.repository

import com.gituploader.Graph
import com.gituploader.data.Status
import com.gituploader.model.GhUser
import com.gituploader.network.ApiException
import com.gituploader.utils.Redact

/** Validates a personal access token against GitHub and persists it (encrypted) on success. */
object SessionRepository {

    suspend fun signIn(rawToken: String): GhUser {
        val token = rawToken.trim()
        if (token.isEmpty()) throw ApiException(0, ApiException.Kind.AUTH, "Paste your personal access token first.")
        Redact.secret = token
        try {
            val user = Graph.api.getUser(token)
            val scopes = user.scopes
            // Classic tokens report their scopes. Fine-grained tokens don't, so they're accepted and checked on use.
            if (scopes != null) {
                val set = scopes.split(',').map { it.trim() }.toSet()
                if ("repo" !in set) {
                    throw ApiException(
                        403, ApiException.Kind.PERMISSION,
                        "This token is missing the 'repo' scope. Generate a new token with 'repo' and 'workflow'."
                    )
                }
                if ("workflow" !in set) {
                    Graph.log.add(Status.WARN, "Token", "No 'workflow' scope: files under .github/workflows can't be pushed.")
                }
            }
            Graph.store.save(token, user)
            Graph.log.add(Status.SUCCESS, "Authentication", "Signed in as ${user.login}")
            return user
        } catch (e: Exception) {
            Redact.secret = Graph.store.token
            throw e
        }
    }

    fun signOut() {
        Graph.store.clear()
        Redact.secret = null
        Graph.log.clear()
    }
}
