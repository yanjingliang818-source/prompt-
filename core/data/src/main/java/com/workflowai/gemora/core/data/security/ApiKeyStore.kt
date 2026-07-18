package com.workflowai.gemora.core.data.security

interface ApiKeyStore {
    fun hasKey(): Boolean
    fun load(): String?
    fun save(apiKey: String)
    fun clear()
}
