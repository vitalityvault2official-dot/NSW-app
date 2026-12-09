package com.story.studio

import com.story.studio.engine.StoryTagParser
import com.story.studio.model.SpeakerRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryTagParserTest {

    @Test
    fun `parses structured Bengali tags and scene indices accurately`() {
        val raw = """
            [IMAGE_PROMPT] Moonlit river village in Bengal, wooden boat, anime style
            [NARRATOR] গভীর রাতে পদ্মা নদীর তীরে বাতাস বইছিল।
            [MALE_1] দেখো অরুণিমা, ওই দূরে আলোর রেখা দেখা যাচ্ছে।
            [FEMALE_1] হ্যাঁ আরিফ, মনে হচ্ছে কেউ লণ্ঠন নিয়ে আসছে।
            [IMAGE_PROMPT] Ancient temple gate hidden inside misty bamboo forest, anime art
            [MALE_2] তোমরা এখানে থামো!
            [FEMALE_2] সাবধানে এগোও।
            [SUMMARY] আরিফ ও অরুণিমা নদীর ধারে রহস্যময় আলোর সন্ধান পায়।
        """.trimIndent()

        val episode = StoryTagParser.parseEpisode(raw, partNumber = 1, fallbackTitle = "নদীর রহস্য")

        assertEquals(2, episode.scenes.size)
        assertEquals(5, episode.segments.size)
        assertEquals(SpeakerRole.NARRATOR, episode.segments[0].role)
        assertEquals(0, episode.segments[0].sceneIndex)
        assertEquals(SpeakerRole.MALE_1, episode.segments[1].role)
        assertEquals(SpeakerRole.FEMALE_1, episode.segments[2].role)
        assertEquals(SpeakerRole.MALE_2, episode.segments[3].role)
        assertEquals(1, episode.segments[3].sceneIndex)
        assertEquals(SpeakerRole.FEMALE_2, episode.segments[4].role)
        assertEquals(1, episode.segments[4].sceneIndex)
        assertTrue(episode.summary.contains("আরিফ"))
    }
}
