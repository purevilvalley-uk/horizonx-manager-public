// SPDX-License-Identifier: GPL-3.0-or-later
// Horizon X manager: PHH Superuser backend fork of KernelSU manager

package com.koushikdutta.superuser

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.LocalSocket
import android.net.LocalSocketAddress
import java.io.DataInputStream
import java.io.File
import java.nio.charset.StandardCharsets

const val DAEMON_SOCKET = "/dev/hz.grayson.dev.daemon"
const val TERMUX_PACKAGE = "com.termux"

data class RootRequest(
    val fromName: String,
    val toName: String,
    val command: String,
    val fromUid: Int,
    val toUid: Int,
    val socketPath: String
)

data class LogEntry(
    val id: Long,
    val date: Long,
    val fromName: String,
    val toName: String,
    val command: String,
    val action: String
)

class PendingRequest(val socket: LocalSocket, val info: RootRequest) {
    fun reply(allow: Boolean) {
        try {
            val bytes = if (allow) "socket:ALLOW" else "socket:DENY"
            socket.outputStream.write(bytes.toByteArray(StandardCharsets.US_ASCII))
            socket.outputStream.flush()
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }
}

object PhhBackend {
    private const val SHELL_UID = 2000
    private const val SHELL_MARKER = "out_of_box_shell_grant"
    private const val TERMUX_MARKER = "termux_root_grant"
    private const val MANAGER_MARKER = "manager_full_grant"

    @Volatile
    private var provisioned = false

    private fun db(context: Context): SQLiteDatabase {
        val database = context.openOrCreateDatabase("su.sqlite", Context.MODE_PRIVATE, null)
        database.execSQL(
            "create table if not exists uid_policy (" +
                "logging integer, desired_name text, username text, policy text, " +
                "until integer, command text not null, uid integer, desired_uid integer, " +
                "package_name text, name text, primary key(uid, command, desired_uid))"
        )
        database.execSQL(
            "create table if not exists log (" +
                "id integer primary key autoincrement, desired_name text, username text, " +
                "uid integer, desired_uid integer, command text not null, date integer, " +
                "action text, package_name text, name text)"
        )
        database.execSQL(
            "create table if not exists settings (key text primary key not null, value text)"
        )
        try {
            database.execSQL("alter table uid_policy add column notification integer")
        } catch (_: Exception) {
        }
        return database
    }

    private fun policyValues(
        uid: Int,
        name: String,
        username: String,
        packageName: String,
        until: Int = 0
    ): ContentValues = ContentValues().apply {
        put("uid", uid)
        put("desired_uid", 0)
        put("command", "")
        put("policy", "allow")
        put("until", until)
        put("logging", 1)
        put("notification", 1)
        put("desired_name", "root")
        put("username", username)
        put("package_name", packageName)
        put("name", name)
    }

    private fun writePolicy(database: SQLiteDatabase, values: ContentValues) {
        database.insertWithOnConflict(
            "uid_policy", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    @Synchronized
    fun ensure(context: Context, forceRefresh: Boolean = false) {
        if (provisioned && !forceRefresh) return
        val database = db(context)
        try {
            val shellMarker = File(context.filesDir, SHELL_MARKER)
            if (!shellMarker.exists()) {
                writePolicy(
                    database,
                    policyValues(
                        uid = SHELL_UID,
                        name = "shell",
                        username = "shell",
                        packageName = "com.android.shell"
                    )
                )
                shellMarker.writeText("shell_uid=2000\npolicy=allow\ncommand=\nuntil=0\n")
            }

            val managerUid = context.packageManager
                .getApplicationInfo(context.packageName, 0).uid
            writePolicy(
                database,
                policyValues(
                    uid = managerUid,
                    name = "Horizon X",
                    username = "Horizon X",
                    packageName = context.packageName
                )
            )
            File(context.filesDir, MANAGER_MARKER).writeText(
                "package=${context.packageName}\nuid=$managerUid\npolicy=allow\ncommand=\n"
            )

            try {
                val termuxUid = context.packageManager
                    .getApplicationInfo(TERMUX_PACKAGE, 0).uid
                writePolicy(
                    database,
                    policyValues(
                        uid = termuxUid,
                        name = "Termux",
                        username = "Termux",
                        packageName = TERMUX_PACKAGE
                    )
                )
                File(context.filesDir, TERMUX_MARKER).writeText(
                    "package=$TERMUX_PACKAGE\nuid=$termuxUid\npolicy=allow\ncommand=\n"
                )
            } catch (_: Exception) {
                // Termux is re-checked on every boot and every Horizon X start.
            }
        } finally {
            database.close()
            provisioned = true
        }
    }

    fun grantedUids(context: Context): Set<Int> {
        val result = HashSet<Int>()
        val database = db(context)
        try {
            database.rawQuery(
                "select uid, policy, command from uid_policy where policy = 'allow'", null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val command = cursor.getString(2) ?: ""
                    if (command.isEmpty()) result.add(cursor.getInt(0))
                }
            }
        } finally {
            database.close()
        }
        return result
    }

    fun grant(context: Context, uid: Int, label: String, packageName: String) {
        val database = db(context)
        try {
            writePolicy(database, policyValues(uid, label, label, packageName))
        } finally {
            database.close()
        }
    }

    fun revoke(context: Context, uid: Int) {
        val database = db(context)
        try {
            database.delete("uid_policy", "uid = ?", arrayOf(uid.toString()))
        } finally {
            database.close()
        }
    }

    fun decide(context: Context, request: RootRequest, allow: Boolean, remember: Boolean) {
        val database = db(context)
        try {
            if (remember) {
                val values = policyValues(
                    uid = request.fromUid,
                    name = request.fromName,
                    username = request.fromName,
                    packageName = request.fromName
                )
                values.put("policy", if (allow) "allow" else "deny")
                writePolicy(database, values)
            }
            val values = ContentValues().apply {
                put("desired_name", request.toName)
                put("username", request.fromName)
                put("uid", request.fromUid)
                put("desired_uid", request.toUid)
                put("command", request.command)
                put("date", System.currentTimeMillis())
                put("action", if (allow) "allow" else "deny")
                put("name", request.fromName)
            }
            database.insert("log", null, values)
        } finally {
            database.close()
        }
    }

    fun logs(context: Context): List<LogEntry> {
        val result = ArrayList<LogEntry>()
        val database = db(context)
        try {
            database.rawQuery(
                "select id, date, username, desired_name, command, action from log order by date desc limit 250",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        LogEntry(
                            id = cursor.getLong(0),
                            date = cursor.getLong(1),
                            fromName = cursor.getString(2) ?: "",
                            toName = cursor.getString(3) ?: "",
                            command = cursor.getString(4) ?: "",
                            action = cursor.getString(5) ?: ""
                        )
                    )
                }
            }
        } finally {
            database.close()
        }
        return result
    }

    fun setting(context: Context, key: String, default: String): String {
        val database = db(context)
        try {
            database.rawQuery("select value from settings where key = ?", arrayOf(key)).use { cursor ->
                if (cursor.moveToNext()) return cursor.getString(0) ?: default
            }
        } finally {
            database.close()
        }
        return default
    }

    fun setSetting(context: Context, key: String, value: String) {
        val database = db(context)
        try {
            val values = ContentValues().apply {
                put("key", key)
                put("value", value)
            }
            database.insertWithOnConflict("settings", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        } finally {
            database.close()
        }
    }

    fun awaitRequest(path: String): PendingRequest? {
        var socket: LocalSocket? = null
        var attempts = 0
        while (socket == null && attempts < 20) {
            try {
                val candidate = LocalSocket()
                candidate.connect(LocalSocketAddress(path, LocalSocketAddress.Namespace.FILESYSTEM))
                socket = candidate
            } catch (_: Exception) {
                attempts++
                try {
                    Thread.sleep(100)
                } catch (_: InterruptedException) {
                }
            }
        }
        val active = socket ?: return null
        return try {
            val payload = LinkedHashMap<String, String>()
            val input = DataInputStream(active.inputStream)
            for (i in 0 until 20) {
                val nameLength = input.readInt()
                if (nameLength <= 0 || nameLength > 20) break
                val nameBytes = ByteArray(nameLength)
                input.readFully(nameBytes)
                val dataLength = input.readInt()
                if (dataLength < 0 || dataLength > 4096) break
                val dataBytes = ByteArray(dataLength)
                input.readFully(dataBytes)
                val name = String(nameBytes, StandardCharsets.UTF_8)
                if (name == "eof") break
                payload[name] = String(dataBytes, StandardCharsets.UTF_8)
            }
            val request = RootRequest(
                fromName = payload["from.name"] ?: "Unknown app",
                toName = payload["to.name"] ?: "root",
                command = payload["command"] ?: "su",
                fromUid = payload["from.uid"]?.toIntOrNull() ?: -1,
                toUid = payload["to.uid"]?.toIntOrNull() ?: 0,
                socketPath = path
            )
            PendingRequest(active, request)
        } catch (e: Exception) {
            try {
                active.close()
            } catch (_: Exception) {
            }
            null
        }
    }
}
