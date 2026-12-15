package com.mrmarley.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Message(val text: String, val fromRose: Boolean)
data class VoiceOption(val id: String, val label: String)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var textToSpeech: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private val voiceOptions = mutableStateOf<List<VoiceOption>>(emptyList())
    private val selectedVoice = mutableStateOf<VoiceOption?>(null)

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                voiceListener?.invoke()
            }
        }

    private var voiceListener: (() -> Unit)? = null
    private var currentMessageListener: ((String) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        textToSpeech = TextToSpeech(this, this)

        setContent {
            var messages by remember {
                mutableStateOf(
                    listOf(
                        Message(
                            "Hello, I'm Rose. Say or type a command, such as 'what time is it'.",
                            true
                        )
                    )
                )
            }
            var listening by remember { mutableStateOf(false) }

            voiceListener = {
                startListening(
                    onListening = { listening = true },
                    onResult = { spoken ->
                        listening = false
                        val result = handleInput(spoken)
                        messages = messages + Message(spoken, false) + result
                        speak(result.text)
                    },
                    onError = { message ->
                        listening = false
                        messages = messages + Message(message, true)
                    }
                )
            }

            RoseTheme {
                RoseScreen(
                    messages = messages,
                    listening = listening,
                    voiceOptions = voiceOptions.value,
                    selectedVoice = selectedVoice.value,
                    onVoiceSelected = { option ->
                        selectedVoice.value = option
                        val voice = textToSpeech?.voices?.firstOrNull { it.name == option.id }
                        if (voice != null) {
                            textToSpeech?.voice = voice
                            textToSpeech?.speak(
                                "Hello, I'm Rose.",
                                TextToSpeech.QUEUE_FLUSH,
                                null,
                                "rose-voice-preview"
                            )
                        }
                    },
                    onVoice = { requestMicrophone() },
                    onSend = { input ->
                        val result = handleInput(input)
                        messages = messages + Message(input, false) + result
                        speak(result.text)
                    }
                )
            }
        }
    }

    private fun requestMicrophone() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            voiceListener?.invoke()
        } else {
            requestPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startListening(
        onListening: () -> Unit,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            onError("Voice recognition is not available on this device.")
            return
        }

        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = onListening()
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onResults(results: Bundle?) {
                    val spoken =
                        results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                    if (spoken.isBlank()) {
                        onError("I did not hear a command.")
                    } else {
                        onResult(spoken)
                    }
                }

                override fun onError(error: Int) {
                    onError("Voice input ended before I received a command.")
                }
            })
        }

        speechRecognizer?.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            }
        )
    }

    private fun handleInput(input: String): Message {
        val command = input.trim().lowercase(Locale.getDefault())
        val response = when {
            command.contains("time") ->
                "It is ${LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))}"

            command.contains("date") ->
                "Today is ${LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d"))}"

            command.contains("hello") || command.contains("hey rose") ||
                command.contains("hi rose") ->
                "Hello. Rose is ready."

            command.contains("help") ->
                "Try asking for the time or date, or say hello."

            else ->
                "I heard: $input. AI command integration is the next step."
        }
        return Message(response, true)
    }

    private fun speak(text: String) {
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "rose-response")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            textToSpeech?.language = Locale.getDefault()
            selectFemaleVoice()
            val localeLanguage = Locale.getDefault().language
            voiceOptions.value = textToSpeech?.voices
                ?.filter { it.locale.language == localeLanguage }
                ?.sortedBy { it.name }
                ?.map { voice ->
                    val label = voice.name
                        .replace(Regex("[-_]"), " ")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .replaceFirstChar { char ->
                            if (char.isLowerCase()) char.titlecase(Locale.getDefault()) else char.toString()
                        }
                    VoiceOption(voice.name, label)
                }
                .orEmpty()
            selectedVoice.value = textToSpeech?.voice?.let { voice ->
                VoiceOption(
                    voice.name,
                    voice.name
                        .replace(Regex("[-_]"), " ")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                )
            }
        }
    }

    private fun selectFemaleVoice() {
        val voices = textToSpeech?.voices?.toList().orEmpty()
        val preferredNames = listOf(
            "female",
            "samantha",
            "victoria",
            "kate",
            "zira",
            "susan",
            "en-us-x",
            "en-gb-x"
        )
        val voice = voices.firstOrNull { candidate ->
            val name = candidate.name.lowercase(Locale.ROOT)
            preferredNames.any { name.contains(it) } &&
                candidate.locale.language == Locale.getDefault().language
        }
        if (voice != null) {
            textToSpeech?.voice = voice
        }
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        super.onDestroy()
    }
}

@Composable
private fun RoseTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}

@Composable
private fun RoseScreen(
    messages: List<Message>,
    listening: Boolean,
    voiceOptions: List<VoiceOption>,
    selectedVoice: VoiceOption?,
    onVoiceSelected: (VoiceOption) -> Unit,
    onVoice: () -> Unit,
    onSend: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var voiceMenuExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF07111F)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text(
                text = "ROSE",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF55C2FF)
            )
            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { message ->
                    val background =
                        if (message.fromRose) Color(0xFF10324A) else Color(0xFF163A65)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            if (message.fromRose) Arrangement.Start else Arrangement.End
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = background,
                            modifier = Modifier.fillMaxWidth(0.82f)
                        ) {
                            Text(
                                text = message.text,
                                modifier = Modifier.padding(12.dp),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            androidx.compose.foundation.layout.Box {
                Button(onClick = { voiceMenuExpanded = true }) {
                    Text(selectedVoice?.label ?: "Choose Rose's voice")
                }
                DropdownMenu(
                    expanded = voiceMenuExpanded,
                    onDismissRequest = { voiceMenuExpanded = false }
                ) {
                    voiceOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                onVoiceSelected(option)
                                voiceMenuExpanded = false
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Type a command") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onSend(draft.trim())
                            draft = ""
                        }
                    }
                ) {
                    Text("Send")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onVoice,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (listening) "Listening..." else "Speak")
            }
        }
    }
}
