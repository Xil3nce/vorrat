package de.frelina.vorrat.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.BadRequestException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.ImageBlockParam
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.TextBlockParam
import dagger.hilt.android.qualifiers.ApplicationContext
import de.frelina.vorrat.domain.ClaudeRecipe
import de.frelina.vorrat.domain.ClaudeRecipeMapper
import de.frelina.vorrat.domain.Recipe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ClaudeRecipeResult {
    data class Ok(val recipe: Recipe) : ClaudeRecipeResult
    /** Auf den Fotos ist kein Rezept zu sehen. */
    data object NoRecipe : ClaudeRecipeResult
    /** Key ungültig oder gesperrt. */
    data object InvalidKey : ClaudeRecipeResult
    /** Guthaben im Anthropic-Konto aufgebraucht. */
    data object NoCredit : ClaudeRecipeResult
    data object NoNetwork : ClaudeRecipeResult
    data object Failed : ClaudeRecipeResult
}

/**
 * Liest Rezeptfotos mit Claude (Anthropic API, eigener API-Key aus den Einstellungen). Die Fotos werden dafür
 * verkleinert an Anthropic geschickt; die Antwort ist ein JSON nach [SCHEMA] und wird zu einem [Recipe].
 */
@Singleton
class ClaudeRecipeReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val json: Json,
) {
    suspend fun read(apiKey: String, uris: List<Uri>): ClaudeRecipeResult = withContext(Dispatchers.IO) {
        val images = uris.mapNotNull(::loadJpegBase64)
        if (images.isEmpty()) return@withContext ClaudeRecipeResult.Failed

        val content = images.map { data ->
            ContentBlockParam.ofImage(
                ImageBlockParam.builder()
                    .source(Base64ImageSource.builder().data(data).mediaType(Base64ImageSource.MediaType.IMAGE_JPEG).build())
                    .build(),
            )
        } + ContentBlockParam.ofText(TextBlockParam.builder().text(PROMPT).build())

        val params = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(16000L)
            .outputConfig(
                OutputConfig.builder()
                    .effort(OutputConfig.Effort.LOW)
                    .format(JsonOutputFormat.builder().schema(SCHEMA).build())
                    .build(),
            )
            .addUserMessageOfContentBlockParams(content)
            .build()

        val client = AnthropicOkHttpClient.builder()
            .apiKey(apiKey)
            .timeout(Duration.ofSeconds(120))
            .build()
        try {
            val response = client.messages().create(params)
            if (response.stopReason().orElse(null) != StopReason.END_TURN) return@withContext ClaudeRecipeResult.Failed
            val text = response.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
            val answer = json.decodeFromString<ClaudeRecipe>(text)
            val recipe = ClaudeRecipeMapper.toRecipe(answer)
            if (!answer.found || ClaudeRecipeMapper.isEmpty(recipe)) ClaudeRecipeResult.NoRecipe else ClaudeRecipeResult.Ok(recipe)
        } catch (e: CancellationException) {
            throw e
        } catch (_: UnauthorizedException) {
            ClaudeRecipeResult.InvalidKey
        } catch (_: PermissionDeniedException) {
            ClaudeRecipeResult.InvalidKey
        } catch (e: BadRequestException) {
            if (e.message.orEmpty().contains("credit", ignoreCase = true)) ClaudeRecipeResult.NoCredit else ClaudeRecipeResult.Failed
        } catch (_: RateLimitException) {
            ClaudeRecipeResult.Failed
        } catch (_: AnthropicIoException) {
            ClaudeRecipeResult.NoNetwork
        } catch (_: Exception) {
            ClaudeRecipeResult.Failed
        } finally {
            client.close()
        }
    }

    /** Foto laden (Drehung aus EXIF wird von ImageDecoder berücksichtigt), auf ≤ [MAX_SIDE] px verkleinern, als JPEG. */
    private fun loadJpegBase64(uri: Uri): String? = try {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = MAX_SIDE.toFloat() / maxOf(w, h)
            if (scale < 1f) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        bitmap.recycle()
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val MODEL = "claude-opus-5-5"
        const val MAX_SIDE = 1568
        const val JPEG_QUALITY = 85

        const val PROMPT = """Die Fotos zeigen ein Rezept (gedruckt, handgeschrieben oder als Screenshot; mehrere Fotos sind mehrere Seiten desselben Rezepts). Lies es vollständig aus und antworte nur mit dem JSON nach dem Schema.

- title: Name des Rezepts.
- servings: Anzahl Portionen, minutes: gesamte Zubereitungszeit in Minuten; 0, wenn es nicht angegeben ist. Nichts schätzen.
- vegetarian: true nur, wenn keine Zutat Fleisch oder Fisch ist.
- ingredients: jede Zutat einzeln in der Reihenfolge des Rezepts. name ohne Menge (z. B. "Mehl"), amount mit Zahl und Einheit so wie im Rezept (z. B. "250 g", "1 EL", "1/2 TL", "2"); leer, wenn keine Menge dasteht. optional: true bei "nach Belieben", "optional" o. Ä. Zwischenüberschriften wie "Für den Teig" sind keine Zutaten.
- steps: die Zubereitungsschritte in Reihenfolge, jeweils als ganzer Satz bzw. Absatz, ohne Nummerierung.
- Text auf Deutsch so übernehmen, wie er dasteht; nur offensichtliche Lesefehler und Silbentrennungen am Zeilenende korrigieren. Fremdsprachige Rezepte ins Deutsche übersetzen.
- found: false, wenn auf den Fotos kein Rezept zu erkennen ist (dann die übrigen Felder leer lassen)."""

        private fun str() = mapOf("type" to "string")
        private fun int() = mapOf("type" to "integer")
        private fun bool() = mapOf("type" to "boolean")
        private fun obj(props: Map<String, Any>) = mapOf(
            "type" to "object",
            "properties" to props,
            "required" to props.keys.toList(),
            "additionalProperties" to false,
        )

        val SCHEMA: JsonOutputFormat.Schema = run {
            val root = obj(
                linkedMapOf(
                    "found" to bool(),
                    "title" to str(),
                    "servings" to int(),
                    "minutes" to int(),
                    "vegetarian" to bool(),
                    "ingredients" to mapOf(
                        "type" to "array",
                        "items" to obj(linkedMapOf("name" to str(), "amount" to str(), "optional" to bool())),
                    ),
                    "steps" to mapOf("type" to "array", "items" to str()),
                ),
            )
            val builder = JsonOutputFormat.Schema.builder()
            root.forEach { (k, v) -> builder.putAdditionalProperty(k, JsonValue.from(v)) }
            builder.build()
        }
    }
}
