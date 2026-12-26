package com.samsung.a16xm.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.samsung.a16xm.assistant.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val ollama = OllamaClient()
    private val messages = mutableListOf<OllamaMessage>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val prefs = getSharedPreferences("assistant", Context.MODE_PRIVATE)
        binding.serverUrl.setText(prefs.getString("serverUrl", "http://10.0.2.2:11434"))
        binding.modelName.setText(prefs.getString("modelName", "qwen2.5:3b"))

        binding.send.setOnClickListener {
            val prompt = binding.message.text.toString().trim()
            if (prompt.isNotEmpty()) sendPrompt(prompt)
        }

        binding.output.append(
            "Commands: open <app name>, home, recents, notifications, accessibility.\n",
        )
    }

    private fun sendPrompt(prompt: String) {
        binding.message.text.clear()
        binding.output.append("\nYou: $prompt\n")
        binding.send.isEnabled = false

        lifecycleScope.launch {
            val serverUrl = binding.serverUrl.text.toString().trim()
            val modelName = binding.modelName.text.toString().trim()
            saveSettings(serverUrl, modelName)

            try {
                val reply = withContext(Dispatchers.IO) {
                    val system = OllamaMessage(
                        role = "system",
                        content = "You are a cautious Android personal assistant. " +
                            "Supported device commands are exactly: open <app name>, home, recents, notifications, accessibility. " +
                            "Never claim an action succeeded unless the app confirmed it.",
                    )
                    messages.add(OllamaMessage("user", prompt))
                    ollama.chat(serverUrl, modelName, listOf(system) + messages)
                }
                messages.add(OllamaMessage("assistant", reply))
                binding.output.append("Assistant: $reply\n")
                handleDeviceCommand(prompt)
            } catch (error: Exception) {
                binding.output.append("Error: ${error.message}\n")
            } finally {
                binding.send.isEnabled = true
            }
        }
    }

    private fun saveSettings(serverUrl: String, modelName: String) {
        getSharedPreferences("assistant", Context.MODE_PRIVATE).edit()
            .putString("serverUrl", serverUrl)
            .putString("modelName", modelName)
            .apply()
    }

    private fun handleDeviceCommand(prompt: String) {
        val command = prompt.trim().lowercase()
        when {
            command == "home" -> performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME,
            )
            command == "recents" -> performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS,
            )
            command == "notifications" -> performGlobalAction(
                android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
            )
            command == "accessibility" -> startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            )
            command.startsWith("open ") -> openApp(command.removePrefix("open ").trim())
        }
    }

    private fun performGlobalAction(action: Int) {
        if (!AssistantAccessibilityService.performGlobalAction(action)) {
            binding.output.append("Action requires Accessibility permission.\n")
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    private fun openApp(query: String) {
        val packages = packageManager.getInstalledApplications(0)
        val app = packages.firstOrNull { app ->
            val label = packageManager.getApplicationLabel(app).toString()
            label.lowercase().contains(query) ||
                app.packageName.lowercase().contains(query)
        } ?: return

        val launch = packageManager.getLaunchIntentForPackage(app.packageName)
        if (launch != null) {
            AlertDialog.Builder(this)
                .setTitle("Open ${packageManager.getApplicationLabel(app)}?")
                .setPositiveButton("Open") { _, _ -> startActivity(launch) }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }
}
