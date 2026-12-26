package com.samsung.a16xm.assistant

import android.content.Context
import android.content.Intent
import android.Manifest
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.samsung.a16xm.assistant.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val ollama = OllamaClient()
    private val gemini = GeminiClient()
    private val messages = mutableListOf<OllamaMessage>()
    private var attachedImageUri: Uri? = null
    private var attachedImageMimeType: String? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null

    private val microphonePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startVoiceInput()
        } else {
            binding.output.append("\nমাইক্রোফোন permission প্রয়োজন।\n")
        }
    }

    private val imagePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            attachedImageUri = uri
            attachedImageMimeType = contentResolver.getType(uri) ?: "image/jpeg"
            binding.output.append("\nছবি সংযুক্ত হয়েছে।\n")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech?.language = Locale.forLanguageTag("bn-BD")
            }
        }

        val prefs = getSharedPreferences("assistant", Context.MODE_PRIVATE)
        binding.serverUrl.setText(prefs.getString("serverUrl", "http://10.0.2.2:11434"))
        binding.apiKey.setText(prefs.getString("geminiApiKey", ""))
        binding.modelName.setText(prefs.getString("modelName", "gemini-2.5-flash"))

        binding.provider.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("Gemini API", "Local Ollama"),
        )
        binding.provider.setSelection(prefs.getInt("provider", 0))

        binding.attachImage.setOnClickListener {
            imagePicker.launch(arrayOf("image/*"))
        }

        binding.voice.setOnClickListener {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                startVoiceInput()
            } else {
                microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        binding.send.setOnClickListener {
            val prompt = binding.message.text.toString().trim()
            if (prompt.isNotEmpty()) sendPrompt(prompt)
        }

        binding.output.append(
            "বাংলা Personal AI প্রস্তুত।\n" +
                "Action: open <app name>, home, recents, notifications, accessibility.\n",
        )
    }

    private fun startVoiceInput() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            binding.output.append("\nএই ডিভাইসে voice input নেই।\n")
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    binding.output.append("\nশুনছি...\n")
                }

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    binding.output.append("\nকথা বুঝতে পারিনি। আবার চেষ্টা করুন।\n")
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!text.isNullOrEmpty()) {
                        binding.message.setText(text)
                        sendPrompt(text)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!text.isNullOrEmpty()) binding.message.setText(text)
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            startListening(intent)
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        textToSpeech?.shutdown()
        textToSpeech = null
        super.onDestroy()
    }

    private fun sendPrompt(prompt: String) {
        binding.message.text.clear()
        binding.output.append("\nYou: $prompt\n")
        if (handleDeviceCommand(prompt)) {
            binding.send.isEnabled = true
            attachedImageUri = null
            attachedImageMimeType = null
            return
        }
        binding.send.isEnabled = false

        lifecycleScope.launch {
            val serverUrl = binding.serverUrl.text.toString().trim()
            val modelName = binding.modelName.text.toString().trim()
            val apiKey = binding.apiKey.text.toString().trim()
            val selectedProvider = binding.provider.selectedItemPosition
            saveSettings(serverUrl, modelName, apiKey)

            try {
                val reply = withContext(Dispatchers.IO) {
                    if (selectedProvider == 0) {
                        if (apiKey.isEmpty()) {
                            throw IllegalStateException(
                                "Gemini API Key দিন। Google AI Studio থেকে free key পাওয়া যাবে।",
                            )
                        }
                        val imageBytes = readAttachedImage()
                        val imageMime = attachedImageMimeType
                        if (imageBytes != null && imageBytes.size > 10 * 1024 * 1024) {
                            throw IllegalStateException("ছবির আকার 10 MB-এর বেশি হলে চলবে না।")
                        }
                        gemini.generate(
                            apiKey,
                            modelName.ifEmpty { "gemini-2.5-flash" },
                            prompt,
                            imageBytes,
                            imageMime,
                        )
                    } else {
                        val system = OllamaMessage(
                            role = "system",
                            content = "You are a cautious Android personal assistant. " +
                                "Supported device commands are exactly: open <app name>, home, recents, notifications, accessibility. " +
                                "Never claim an action succeeded unless the app confirmed it.",
                        )
                        messages.add(OllamaMessage("user", prompt))
                        ollama.chat(serverUrl, modelName, listOf(system) + messages)
                    }
                }
                if (selectedProvider == 1) {
                    messages.add(OllamaMessage("assistant", reply))
                }
                binding.output.append("Assistant: $reply\n")
                textToSpeech?.speak(
                    reply,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "assistant-response",
                )
            } catch (error: Exception) {
                binding.output.append("Error: ${error.message}\n")
            } finally {
                binding.send.isEnabled = true
                attachedImageUri = null
                attachedImageMimeType = null
            }
        }
    }

    private fun readAttachedImage(): ByteArray? =
        attachedImageUri?.let { uri ->
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }

    private fun saveSettings(serverUrl: String, modelName: String, apiKey: String) {
        getSharedPreferences("assistant", Context.MODE_PRIVATE).edit()
            .putString("serverUrl", serverUrl)
            .putString("modelName", modelName)
            .putString("geminiApiKey", apiKey)
            .putInt("provider", binding.provider.selectedItemPosition)
            .apply()
    }

    private fun handleDeviceCommand(prompt: String): Boolean {
        val command = prompt.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        when (command) {
            "home", "হোম", "হোমে যাও", "হোমে নিয়ে যাও",
            "হোম স্ক্রিনে যাও", "হোম স্ক্রিন দেখাও" -> {
                announceGlobalAction(
                    android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME,
                    "হোম স্ক্রিনে যাচ্ছি।",
                )
                return true
            }
            "recents", "recent apps", "সাম্প্রতিক অ্যাপ", "সাম্প্রতিক অ্যাপ দেখাও",
            "খোলা অ্যাপ দেখাও", "রিসেন্টস", "রিসেন্ট অ্যাপ দেখাও" -> {
                announceGlobalAction(
                    android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS,
                    "সাম্প্রতিক অ্যাপ দেখাচ্ছি।",
                )
                return true
            }
            "notifications", "বিজ্ঞপ্তি দেখাও", "নোটিফিকেশন দেখাও",
            "নোটিফিকেশন প্যানেল খোলো", "নোটিফিকেশন খুলে দাও" -> {
                announceGlobalAction(
                    android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
                    "নোটিফিকেশন দেখাচ্ছি।",
                )
                return true
            }
            "accessibility", "অ্যাক্সেসিবিলিটি", "অ্যাক্সেসিবিলিটি সেটিংস খোলো",
            "অ্যাক্সেসিবিলিটি সেটিংস দেখাও" -> {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                speakAction("অ্যাক্সেসিবিলিটি সেটিংস খুলছি।")
                return true
            }
        }

        val appQuery = extractAppQuery(command) ?: return false
        if (appQuery.isBlank()) return false
        if (!openApp(appQuery)) {
            val message = "“$appQuery” নামে কোনো app খুঁজে পাইনি।"
            binding.output.append("$message\n")
            speakAction(message)
        }
        return true
    }

    private fun extractAppQuery(command: String): String? {
        val prefixes = listOf(
            "open ",
            "ওপেন ",
            "অ্যাপ খোলো ",
            "অ্যাপ খুলুন ",
            "খোলো ",
            "খুলুন ",
            "চালু করো ",
            "চালু করুন ",
            "খুলে দাও ",
        )
        prefixes.firstOrNull(command::startsWith)?.let { prefix ->
            return command.removePrefix(prefix).removePrefix("অ্যাপ ").trim()
        }

        val suffixes = listOf(
            " খোলো",
            " খুলুন",
            " চালু করো",
            " চালু করুন",
            " খুলে দাও",
            " ওপেন করো",
            " ওপেন করুন",
        )
        suffixes.firstOrNull(command::endsWith)?.let { suffix ->
            return command.removeSuffix(suffix).removePrefix("অ্যাপ ").trim()
        }
        return null
    }

    private fun speakAction(message: String) {
        textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "device-action")
    }

    private fun announceGlobalAction(action: Int, successMessage: String) {
        if (performGlobalAction(action)) {
            speakAction(successMessage)
        } else {
            val message = "ডিভাইস action-এর জন্য Accessibility permission চালু করুন।"
            binding.output.append("$message\n")
            speakAction(message)
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    private fun performGlobalAction(action: Int): Boolean {
        return AssistantAccessibilityService.performGlobalAction(action)
    }

    private fun openApp(query: String): Boolean {
        val packages = packageManager.getInstalledApplications(0)
        val app = packages.firstOrNull { app ->
            val label = packageManager.getApplicationLabel(app).toString()
            label.lowercase().contains(query) ||
                app.packageName.lowercase().contains(query)
        } ?: return false

        val launch = packageManager.getLaunchIntentForPackage(app.packageName)
        if (launch != null) {
            val label = packageManager.getApplicationLabel(app).toString()
            AlertDialog.Builder(this)
                .setTitle("$label খুলতে চান?")
                .setPositiveButton("খুলুন") { _, _ ->
                    startActivity(launch)
                    speakAction("$label খুলছি।")
                }
                .setNegativeButton("বাতিল", null)
                .show()
            speakAction("$label খুলতে নিশ্চিত করুন।")
            return true
        }
        return false
    }
}
