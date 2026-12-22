package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.BoreholeRecord
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "BoreholeAiExtractor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val SYSTEM_INSTRUCTION = """
أنت خبير هندسي متخصص في قراءة واستخلاص بيانات المناقب والآبار المائية (Forages / Puits / Boreholes) من الصور والوثائق الرسمية والجداول والخرائط الميدانية باللغات العربية والفرنسية والإنجليزية.
مهمتك:
1. افحص جميع الصور المرفقة بدقة متناهية واستخرج كل منقب أو بئر يظهر فيها. إذا احتوت الصورة على جدول به عدة مناقب، استخرج كل صف كعنصر مستقل داخل المصفوفة boreholes.
2. لا تخترع أو تخمّن أي رقم غير مقروء. إذا لم توجد المعلومة، اترك الحقل فارغاً "".
3. انسخ الإحداثيات (X/Y أو E/N أو UTM أو Lambert أو WGS84 Lat/Lng) بنفس دقتها وأرقامها الكاملة، وافصل بين إحداثيات المنقب (wellCoordinates) وإحداثيات حدود أو مركز الأرض/المستثمرة (landCoordinates).
4. حافظ على الوحدات عند وجودها (مثل: ل/ث أو l/s أو m3/h للتدفق، هكتار أو ha أو م² أو m2 للمساحة، م أو m للعمق ومنسوب الماء، مم أو pouce للقطر).
5. اجمع كل معلومة إضافية متعلقة بالمنقب لم تندرج في الحقول المخصصة داخل حقل extraDetails بشكل منظم ومختصر (مثل ملاحظات تقنية، إحداثيات إضافية، نوع التجهيز، نتائج التحليل، الملوحة/التوصيلية الكهربائية، أعماق الطبقات، مراجع القرار الإداري).
6. ترجم المصطلحات التقنية الواضحة للعربية مع الاحتفاظ بالرموز والأرقام وأسماء المواقع الأصلية عند الحاجة لعدم فقدان الدقة.
"""

class BoreholeAiExtractor {

    private val boreholeItemSchema = Schema.obj(
        properties = mapOf(
            "wellName" to Schema.string(description = "اسم أو رمز المنقب أو البئر (مثل منقب F1، بئر رقم 3)"),
            "ownerName" to Schema.string(description = "اسم المالك أو المستثمر أو الجهة المستفيدة"),
            "permitNumber" to Schema.string(description = "رقم الرخصة أو القرار أو المرجع الإداري"),
            "locationName" to Schema.string(description = "الولاية أو البلدية أو المنطقة أو المكان المسمى"),
            "wellCoordinates" to Schema.string(description = "إحداثيات المنقب بدقة كاملة (X/Y أو E/N أو Lat/Lng)"),
            "wellCoordSystem" to Schema.string(description = "نظام الإحداثيات إن ذكر (UTM, WGS84, Lambert, etc.)"),
            "landCoordinates" to Schema.string(description = "إحداثيات الأرض أو حدود القطعة / الزوايا إن وجدت"),
            "flowRate" to Schema.string(description = "التدفق (Débit) مع الوحدة إن وجد"),
            "area" to Schema.string(description = "المساحة (Superficie) مع الوحدة إن وجدت"),
            "depth" to Schema.string(description = "العمق الكلي (Profondeur) مع الوحدة إن وجد"),
            "waterLevel" to Schema.string(description = "منسوب الماء الساكن أو الديناميكي (NS / ND) مع الوحدة"),
            "casingDiameter" to Schema.string(description = "قطر التغليف أو الأنبوب (Tubage / Diamètre)"),
            "pumpDetails" to Schema.string(description = "تفاصيل المضخة أو الاستطاعة أو العمق إن وجدت"),
            "waterUse" to Schema.string(description = "الاستعمال (سقي فلاحي، شرب، صناعي...)"),
            "aquiferType" to Schema.string(description = "الطبقة المائية أو التكوين الجيولوجي إن ذكر"),
            "drillingDate" to Schema.string(description = "تاريخ الحفر أو الإنجاز أو الرخصة إن وجد"),
            "status" to Schema.string(description = "الحالة (مستغل، قيد الإنجاز، متوقف، جاف...)"),
            "extraDetails" to Schema.string(description = "كل البيانات والملاحظات الإضافية المتعلقة بالمنقب")
        ),
        optionalProperties = listOf(
            "ownerName", "permitNumber", "locationName", "wellCoordSystem",
            "landCoordinates", "flowRate", "area", "depth", "waterLevel",
            "casingDiameter", "pumpDetails", "waterUse", "aquiferType",
            "drillingDate", "status", "extraDetails"
        )
    )

    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "boreholes" to Schema.array(
                items = boreholeItemSchema,
                description = "قائمة بجميع المناقب أو الآبار المستخلصة من الصور"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = extractionSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = buildConfig(level),
            systemInstruction = content { text(SYSTEM_INSTRUCTION) }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun extractBoreholes(
        bitmaps: List<Bitmap>,
        userHint: String,
        onProgressText: (String) -> Unit = {}
    ): Result<List<BoreholeRecord>> {
        if (bitmaps.isEmpty()) {
            return Result.failure(IllegalArgumentException("يرجى إضافة صورة واحدة على الأقل."))
        }
        return try {
            val promptText = buildString {
                append("استخلص جميع بيانات المناقب والآبار من هذه الصور بدقة عالية وفق المخطط المطلوب. ")
                append("شمل الأسماء، إحداثيات المناقب، إحداثيات الأرض، التدفق إن وجد، المساحة إن وجدت، العمق، ")
                append("وكل ما يتعلق بكل منقب.")
                if (userHint.isNotBlank()) {
                    append("\nتوجيه إضافي من المستخدم: ")
                    append(userHint.trim())
                }
            }

            val multimodalContent = content {
                bitmaps.forEach { bitmap ->
                    image(bitmap)
                }
                text(promptText)
            }

            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(multimodalContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onProgressText("تمت قراءة ${buffer.length} حرف من البيانات…")
                    }
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("أعاد الذكاء الاصطناعي استجابة فارغة."))
            }

            val parsed = parseBoreholesJson(rawJson)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI extraction timed out after fallback attempt", e)
            Result.failure(Exception("انتهت مهلة تحليل الصور. يرجى المحاولة بصور أقل أو إعادة المحاولة."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI borehole extraction failed", e)
            Result.failure(e)
        }
    }

    private fun parseBoreholesJson(jsonString: String): List<BoreholeRecord> {
        val root = JSONObject(jsonString)
        val array = root.optJSONArray("boreholes") ?: return emptyList()
        val results = mutableListOf<BoreholeRecord>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val record = BoreholeRecord(
                wellName = obj.optCleanString("wellName"),
                ownerName = obj.optCleanString("ownerName"),
                permitNumber = obj.optCleanString("permitNumber"),
                locationName = obj.optCleanString("locationName"),
                wellCoordinates = obj.optCleanString("wellCoordinates"),
                wellCoordSystem = obj.optCleanString("wellCoordSystem"),
                landCoordinates = obj.optCleanString("landCoordinates"),
                flowRate = obj.optCleanString("flowRate"),
                area = obj.optCleanString("area"),
                depth = obj.optCleanString("depth"),
                waterLevel = obj.optCleanString("waterLevel"),
                casingDiameter = obj.optCleanString("casingDiameter"),
                pumpDetails = obj.optCleanString("pumpDetails"),
                waterUse = obj.optCleanString("waterUse"),
                aquiferType = obj.optCleanString("aquiferType"),
                drillingDate = obj.optCleanString("drillingDate"),
                status = obj.optCleanString("status"),
                extraDetails = obj.optCleanString("extraDetails"),
                sourceType = BoreholeRecord.SOURCE_AI_SCAN
            ).sanitized()

            // Skip completely empty entries
            val hasAnyInfo = listOf(
                record.wellName, record.ownerName, record.permitNumber,
                record.locationName, record.wellCoordinates, record.landCoordinates,
                record.flowRate, record.area, record.depth, record.extraDetails
            ).any { it.isNotBlank() }

            if (hasAnyInfo) {
                results.add(record)
            }
        }
        return results
    }

    private fun JSONObject.optCleanString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key, "").trim()
    }
}
