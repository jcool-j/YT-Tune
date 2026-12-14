package com.hasharferyf.yttune

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.webkit.JavaScriptReplyProxy
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.Executors

internal class MediaSaver(private val activity: ComponentActivity) {
    private val resolver = activity.contentResolver
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var dialog: AlertDialog? = null
    private var current: Job? = null
    private var picking: Job? = null
    private val picker = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val job = picking
        picking = null
        if (job != null && job === current) {
            val uri = it.data?.data
            if (it.resultCode == Activity.RESULT_OK && uri?.scheme == "content") open(job, uri)
            else cancel()
        }
    }
    private val timeout = Runnable { cancel() }
    private fun arm() {
        main.removeCallbacks(timeout)
        main.postDelayed(timeout, 120000)
    }
    private class Job(val spec: Transfer, val reply: JavaScriptReplyProxy) {
        val key = UUID.randomUUID().toString().replace("-", "")
        var offset = 0L
        var writing = true
        var uri: Uri? = null
        var out: OutputStream? = null
        @Volatile var cancelled = false
        fun respond(value: String) {
            runCatching { reply.postMessage(spec.id + "|" + value) }
        }
    }

    fun handle(message: String, reply: JavaScriptReplyProxy, visible: Boolean) {
        if (message.length > 65700) return
        if (message == "failed" && visible) {
            Toast.makeText(activity, R.string.save_failed, Toast.LENGTH_LONG).show()
            return
        }
        if (message.startsWith("begin|")) {
            val spec = Transfer.parse(message)
            if (spec == null || current != null || picking != null || !visible) {
                val id = message.substringAfter('|').substringBefore('|')
                if (id.matches(Regex("[a-f0-9]{32}"))) reply.postMessage(id + "|fail")
                return
            }
            val job = Job(spec, reply)
            current = job
            arm()
            dialog = AlertDialog.Builder(activity)
                .setCustomTitle(Credits.banner(activity))
                .setMessage(activity.getString(R.string.confirm_download, spec.name) + "\n" +
                    android.text.format.Formatter.formatFileSize(activity, spec.size))
                .setOnCancelListener { cancel() }
                .setNegativeButton(android.R.string.cancel) { _, _ -> cancel() }
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    if (current !== job) return@setPositiveButton
                    if (Build.VERSION.SDK_INT >= 29) open(job, null)
                    else {
                        picking = job
                        runCatching {
                            picker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = spec.mime
                                putExtra(Intent.EXTRA_TITLE, spec.name)
                            })
                        }.onFailure { picking = null; cancel() }
                    }
                }.show()
            return
        }
        val job = current ?: return
        if (message == "cancel|" + job.spec.id) { cancel(); return }
        val fields = message.split('|', limit = 5)
        if (fields.size != 5 || fields[0] != "chunk" || fields[1] != job.spec.id || fields[2] != job.key) return
        if (job.writing || fields[3].toLongOrNull() != job.offset) { cancel(); return }
        job.writing = true
        arm()
        val offset = job.offset
        io.execute {
            try {
                if (job.cancelled) return@execute
                val bytes = job.spec.decode(fields[4], offset)
                val stream = checkNotNull(job.out)
                stream.write(bytes)
                val next = offset + bytes.size
                val done = next == job.spec.size
                if (done) {
                    stream.close()
                    job.out = null
                    if (job.cancelled) return@execute
                    if (Build.VERSION.SDK_INT >= 29) {
                        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                        check(resolver.update(checkNotNull(job.uri), values, null, null) == 1)
                    }
                    job.uri = null
                }
                main.post {
                    if (current !== job) return@post
                    job.offset = next
                    job.writing = false
                    if (done) {
                        clear()
                        job.respond("done")
                        Toast.makeText(activity, activity.getString(R.string.saved, job.spec.name), Toast.LENGTH_LONG).show()
                    } else {
                        val percent = (100 * next / job.spec.size).toInt()
                        if (percent != (100 * offset / job.spec.size).toInt())
                            dialog?.setMessage(job.spec.name + "\n" + percent + "%")
                        job.respond("next")
                    }
                }
            } catch (_: Exception) { fail(job) }
        }
    }

    private fun open(job: Job, selected: Uri?) {
        arm()
        dialog = AlertDialog.Builder(activity)
            .setCustomTitle(Credits.banner(activity))
            .setMessage(job.spec.name + "\n0%")
            .setNegativeButton(android.R.string.cancel) { _, _ -> cancel() }
            .setOnCancelListener { cancel() }.show()
        io.execute {
            try {
                job.uri = if (Build.VERSION.SDK_INT >= 29) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, job.spec.name)
                        put(MediaStore.MediaColumns.MIME_TYPE, job.spec.mime)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                } else selected
                job.out = checkNotNull(resolver.openOutputStream(checkNotNull(job.uri), "w"))
                main.post {
                    if (current === job) {
                        job.writing = false
                        job.respond(job.key)
                    }
                }
            } catch (_: Exception) { fail(job) }
        }
    }

    private fun fail(job: Job) {
        main.post {
            if (job === current) {
                cancel()
                Toast.makeText(activity, R.string.save_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    private fun clear() {
        main.removeCallbacks(timeout)
        current = null
        dialog?.dismiss()
        dialog = null
    }
    fun cancel() {
        val job = current ?: return
        job.cancelled = true
        clear()
        job.respond("fail")
        io.execute {
            runCatching { job.out?.close() }
            job.uri?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
        }
    }
    fun close() { cancel(); io.shutdown() }
}
