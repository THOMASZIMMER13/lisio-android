package org.grakovne.lissen.server

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// the account made by tools/ci/abs-server.sh, which only exists in that throwaway server
internal const val SERVER_USER = "lisio"
internal const val SERVER_PASSWORD = "lisio-test-server"

/** The same account elsewhere: the web player, another phone. */
internal class OtherDevice(
  private val host: String,
) {
  fun listenTo(
    bookId: String,
    at: Double,
    duration: Double,
  ) {
    // a finished book taken up again goes back to its start, whatever position comes with it:
    // first not finished any more, then where it is
    request("PATCH", "/api/me/progress/$bookId", JSONObject().put("isFinished", false))
    request(
      "PATCH",
      "/api/me/progress/$bookId",
      JSONObject()
        .put("currentTime", at)
        .put("duration", duration)
        .put("progress", at / duration)
        .put("isFinished", false),
    )
  }

  fun positionOf(bookId: String): Double = JSONObject(request("GET", "/api/me/progress/$bookId", null)).getDouble("currentTime")

  private fun signIn(): String =
    JSONObject(
      send(
        "POST",
        "/login",
        JSONObject().put("username", SERVER_USER).put("password", SERVER_PASSWORD),
        mapOf("x-return-tokens" to "true"),
      ),
    ).getJSONObject("user").getString("accessToken")

  private fun request(
    method: String,
    path: String,
    body: JSONObject?,
  ): String = send(method, path, body, mapOf("Authorization" to "Bearer ${signIn()}"))

  private fun send(
    method: String,
    path: String,
    body: JSONObject?,
    headers: Map<String, String>,
  ): String {
    val connection = URL(host + path).openConnection() as HttpURLConnection
    connection.requestMethod = method
    connection.setRequestProperty("Content-Type", "application/json")
    headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
    if (body != null) {
      connection.doOutput = true
      connection.outputStream.use { it.write(body.toString().toByteArray()) }
    }
    check(connection.responseCode in 200..299) { "$method $path: ${connection.responseCode}" }
    return connection.inputStream.bufferedReader().use { it.readText() }
  }
}
