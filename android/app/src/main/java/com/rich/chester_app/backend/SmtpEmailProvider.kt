package com.rich.chester_app.backend

import com.rich.chester_app.data.Vacancy
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64
import java.util.UUID
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

open class SmtpException(message: String) : IOException(message)

class SmtpAuthException(message: String) : SmtpException(message)

class SmtpEmailProvider(
    private val username: String,
    private val appPassword: String,
    private val host: String,
    private val port: Int,
    private val timeoutSeconds: Int,
) {
    fun send(
        vacancy: Vacancy,
        draft: EmailDraft,
        attachmentFilename: String,
        attachmentContent: ByteArray,
    ) {
        val timeoutMs = timeoutSeconds * 1000
        val plain = Socket()
        try {
            plain.connect(InetSocketAddress(host, port), timeoutMs)
            plain.soTimeout = timeoutMs
            val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(plain, host, port, true) as SSLSocket
            ssl.soTimeout = timeoutMs
            ssl.startHandshake()
            ssl.use { socket ->
                val reader = BufferedReader(
                    InputStreamReader(socket.inputStream, Charsets.US_ASCII),
                )
                val writer = BufferedWriter(
                    OutputStreamWriter(socket.outputStream, Charsets.US_ASCII),
                )
                expect(reader, 220)
                command(writer, reader, "EHLO localhost", 250)
                command(writer, reader, "AUTH LOGIN", 334)
                command(writer, reader, encodeUsername(username), 334)
                command(writer, reader, encodeUsername(appPassword), 235)
                command(writer, reader, "MAIL FROM:<$username>", 250)
                val rcpt = sendCommand(writer, reader, "RCPT TO:<${vacancy.email.orEmpty()}>")
                if (rcpt !in setOf(250, 251)) {
                    throw SmtpException("The recipient was refused by the SMTP server.")
                }
                command(writer, reader, "DATA", 354)
                val message = buildMessage(vacancy, draft, attachmentFilename, attachmentContent)
                writer.write(message)
                writer.write(".\r\n")
                writer.flush()
                expect(reader, 250)
                try {
                    writer.write("QUIT\r\n")
                    writer.flush()
                } catch (_: Exception) {
                    // The message was already accepted by the server.
                }
            }
        } finally {
            try {
                plain.close()
            } catch (_: Exception) {
                // Ignore close failures.
            }
        }
    }

    fun verifyCredentials() {
        val timeoutMs = timeoutSeconds * 1000
        val plain = Socket()
        try {
            plain.connect(InetSocketAddress(host, port), timeoutMs)
            plain.soTimeout = timeoutMs
            val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                .createSocket(plain, host, port, true) as SSLSocket
            ssl.soTimeout = timeoutMs
            ssl.startHandshake()
            ssl.use { socket ->
                val reader = BufferedReader(
                    InputStreamReader(socket.inputStream, Charsets.US_ASCII),
                )
                val writer = BufferedWriter(
                    OutputStreamWriter(socket.outputStream, Charsets.US_ASCII),
                )
                expect(reader, 220)
                command(writer, reader, "EHLO localhost", 250)
                command(writer, reader, "AUTH LOGIN", 334)
                command(writer, reader, encodeUsername(username), 334)
                val authCode = sendCommand(writer, reader, encodeUsername(appPassword))
                if (authCode != 235) {
                    throw SmtpAuthException("SMTP authentication failed.")
                }
                try {
                    writer.write("QUIT\r\n")
                    writer.flush()
                } catch (_: Exception) {
                    // The credentials were already accepted.
                }
            }
        } finally {
            try {
                plain.close()
            } catch (_: Exception) {
                // Ignore close failures.
            }
        }
    }

    private fun encodeUsername(value: String): String =
        Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))

    private fun command(
        writer: BufferedWriter,
        reader: BufferedReader,
        command: String,
        expected: Int,
    ) {
        val response = sendCommand(writer, reader, command)
        if (response != expected) {
            throw SmtpException("SMTP server returned an unexpected response.")
        }
    }

    private fun sendCommand(
        writer: BufferedWriter,
        reader: BufferedReader,
        command: String,
    ): Int {
        writer.write(command)
        writer.write("\r\n")
        writer.flush()
        return readResponse(reader)
    }

    private fun expect(reader: BufferedReader, expected: Int) {
        val code = readResponse(reader)
        if (code != expected) {
            throw SmtpException("SMTP server returned an unexpected response.")
        }
    }

    private fun readResponse(reader: BufferedReader): Int {
        val first = reader.readLine() ?: throw SmtpException("SMTP server closed the connection.")
        if (first.length < 3) throw SmtpException("SMTP server returned an invalid response.")
        val code = first.take(3).toIntOrNull()
            ?: throw SmtpException("SMTP server returned an invalid response.")
        var line = first
        while (line.length > 3 && line[3] == '-') {
            line = reader.readLine()
                ?: throw SmtpException("SMTP server closed the connection.")
        }
        return code
    }

    private fun buildMessage(
        vacancy: Vacancy,
        draft: EmailDraft,
        attachmentFilename: String,
        attachmentContent: ByteArray,
    ): String {
        val newline = "\r\n"
        val boundary = "----=_ChesJob_${UUID.randomUUID().toString().replace("-", "")}"
        val encoder = Base64.getMimeEncoder(76, newline.toByteArray(Charsets.US_ASCII))
        val bodyBase64 = encoder.encodeToString(draft.body.toByteArray(Charsets.UTF_8))
        val attachmentBase64 = encoder.encodeToString(attachmentContent)
        return buildString {
            append("From: ").append(username).append(newline)
            append("To: ").append(vacancy.email.orEmpty()).append(newline)
            append("Subject: ").append(encodeHeader(draft.subject)).append(newline)
            append("MIME-Version: 1.0").append(newline)
            append("Content-Type: multipart/mixed; boundary=\"").append(boundary).append("\"")
            append(newline).append(newline)
            append("--").append(boundary).append(newline)
            append("Content-Type: text/plain; charset=UTF-8").append(newline)
            append("Content-Transfer-Encoding: base64").append(newline).append(newline)
            append(bodyBase64).append(newline)
            append("--").append(boundary).append(newline)
            append("Content-Type: application/pdf; name=\"").append(attachmentFilename).append("\"")
            append(newline)
            append("Content-Disposition: attachment; filename=\"").append(attachmentFilename).append("\"")
            append(newline)
            append("Content-Transfer-Encoding: base64").append(newline).append(newline)
            append(attachmentBase64).append(newline)
            append("--").append(boundary).append("--").append(newline)
        }
    }

    private fun encodeHeader(value: String): String {
        if (value.all { it.code in 32..126 }) return value
        val encoded = Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))
        return "=?UTF-8?B?$encoded?="
    }
}
