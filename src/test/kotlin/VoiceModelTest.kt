import com.fitzy.echonews.engine.voice.voiceFiles
import kotlin.test.*

class VoiceModelTest {
    private fun file(path: String, size: Int, lfs: String? = null) =
        """{"type":"file","path":"$path","size":$size${lfs?.let { ",\"lfs\":{\"oid\":\"$it\"}" } ?: ""}}"""

    @Test fun keepsOnlyWhatAnEnglishVoiceNeeds() {
        val json = "[" + listOf(file("en_US-amy-low.onnx", 9, "abc"), file("tokens.txt", 3), file("espeak-ng-data/en_dict", 2),
            file("espeak-ng-data/fr_dict", 2), file("espeak-ng-data/lang/gmw/en-US", 1), file("README.md", 1), file("vits.py", 1),
            """{"type":"directory","path":"espeak-ng-data","size":0}""").joinToString(",") + "]"
        val files = voiceFiles(json)
        assertEquals(listOf("en_US-amy-low.onnx", "tokens.txt", "espeak-ng-data/en_dict", "espeak-ng-data/lang/gmw/en-US"), files.map { it.path })
        assertEquals("abc", files.first().sha256)
    }
    @Test fun refusesPathsThatLeaveTheFolder() {
        assertFails { voiceFiles("[${file("espeak-ng-data/../../x", 1)}]") }
    }
}
