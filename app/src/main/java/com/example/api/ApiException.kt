package com.example.api

import java.io.IOException

/**
 * Typed exception hierarchy for REST API status codes, timeouts, and network failures.
 */
sealed class ApiException(
    override val message: String,
    val statusCode: Int? = null,
    override val cause: Throwable? = null
) : IOException(message, cause) {

    class BadRequest(message: String = "Invalid request parameters (400).") :
        ApiException(message, 400)

    class Unauthorized(message: String = "Authentication required by API server (401).") :
        ApiException(message, 401)

    class NotFound(message: String = "The requested resource was not found (404).") :
        ApiException(message, 404)

    class ServerError(code: Int, message: String = "Upstream server error ($code). Please retry.") :
        ApiException(message, code)

    class Timeout(cause: Throwable? = null) :
        ApiException("Request timed out. Please check your connection and retry.", null, cause)

    class NetworkUnavailable(cause: Throwable? = null) :
        ApiException("Network connection failed. Check your internet and try again.", null, cause)

    class ParseError(cause: Throwable? = null) :
        ApiException("Received unexpected data format from server.", null, cause)

    class HttpUnexpected(code: Int, message: String = "Unexpected HTTP status ($code).") :
        ApiException(message, code)
}
