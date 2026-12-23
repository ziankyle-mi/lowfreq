package dev.ziankyle.lowfreq.core.data.stream

import dev.ziankyle.lowfreq.core.model.formatDuration
import dev.ziankyle.lowfreq.core.model.formatMonoTime
import dev.ziankyle.lowfreq.core.model.formatStorageSize
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamAndFormatTest {

    @Test
    fun parsesInnerTubeDurations() {
        assertEquals(151_000L, InnerTubeClient.parseDurationText("2:31"))
        assertEquals(3_661_000L, InnerTubeClient.parseDurationText("1:01:01"))
        assertNull(InnerTubeClient.parseDurationText("Live"))
        assertNull(InnerTubeClient.parseDurationText("3:xx"))
    }

    @Test
    fun upgradesThumbnailDimensions() {
        val src = "https://lh3.googleusercontent.com/abc=w60-h60-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w544-h544-l90-rj",
            InnerTubeClient.upgradeThumbSize(src),
        )
    }

    @Test
    fun formatsDisplayTimesAndStorage() {
        assertEquals("2:31", formatDuration(151_000L))
        assertEquals("02:31", formatMonoTime(151_000L))
        assertEquals("0 mb", formatStorageSize(0L))
        assertEquals("10 mb", formatStorageSize(10L * 1024L * 1024L))
    }

    @Test
    fun extractsRadioTracksAndSkipsVideoCounterparts() {
        val sampleJson = """
        {
          "contents": {
            "playlistPanelRenderer": {
              "contents": [
                {
                  "playlistPanelVideoWrapperRenderer": {
                    "primaryRenderer": {
                      "playlistPanelVideoRenderer": {
                        "videoId": "abc12345678",
                        "title": { "runs": [ { "text": "Get You" } ] },
                        "shortBylineText": { "runs": [ { "text": "Daniel Caesar" } ] },
                        "longBylineText": {
                          "runs": [
                            { "text": "Daniel Caesar" },
                            { "text": " • " },
                            { "text": "Freudian" },
                            { "text": " • " },
                            { "text": "2017" }
                          ]
                        },
                        "lengthText": { "runs": [ { "text": "4:38" } ] },
                        "thumbnail": {
                          "thumbnails": [
                            { "url": "https://lh3.googleusercontent.com/cover=w120-h120", "width": 120 }
                          ]
                        },
                        "badges": [ { "musicInlineBadgeRenderer": { "icon": { "iconType": "MUSIC_EXPLICIT_BADGE" } } } ]
                      }
                    },
                    "counterpart": [
                      {
                        "counterpartRenderer": {
                          "playlistPanelVideoRenderer": {
                            "videoId": "vid99999999",
                            "title": { "runs": [ { "text": "Get You (Official Video)" } ] },
                            "shortBylineText": { "runs": [ { "text": "Daniel Caesar" } ] }
                          }
                        }
                      }
                    ]
                  }
                }
              ]
            }
          }
        }
        """.trimIndent()

        val client = InnerTubeClient(OkHttpClient())
        val parsed = client.extractRadioTracksFromElement(Json.parseToJsonElement(sampleJson))

        assertEquals(1, parsed.size)
        val first = parsed.first()
        assertEquals("abc12345678", first.id)
        assertEquals("Get You", first.title)
        assertEquals("Daniel Caesar", first.artist)
        assertEquals("Freudian", first.album)
        assertEquals(278_000L, first.durationMs)
        assertTrue(first.isExplicit)
        assertEquals("https://lh3.googleusercontent.com/cover=w544-h544", first.thumbnailUrl)
    }
}
