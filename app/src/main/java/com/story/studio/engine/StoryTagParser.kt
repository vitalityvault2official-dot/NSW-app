package com.story.studio.engine

import com.story.studio.model.SpeakerRole
import com.story.studio.model.StoryEpisode
import com.story.studio.model.StoryScene
import com.story.studio.model.StorySegment
import java.util.UUID

object StoryTagParser {

    private val tagRegex = Regex(
        """\[(IMAGE_PROMPT|NARRATOR|MALE_1|FEMALE_1|MALE_2|FEMALE_2|SUMMARY)]""",
        RegexOption.IGNORE_CASE,
    )

    fun parseEpisode(
        rawText: String,
        partNumber: Int,
        fallbackTitle: String,
    ): StoryEpisode {
        val scenes = mutableListOf<StoryScene>()
        val segments = mutableListOf<StorySegment>()
        val summaryBuilder = StringBuilder()

        val matches = tagRegex.findAll(rawText).toList()
        var activeSceneIndex = 0

        if (matches.isEmpty()) {
            val cleaned = rawText.trim()
            if (cleaned.isNotEmpty()) {
                segments += StorySegment(
                    id = UUID.randomUUID().toString(),
                    role = SpeakerRole.NARRATOR,
                    text = cleaned,
                    sceneIndex = 0,
                )
            }
        } else {
            for (i in matches.indices) {
                val match = matches[i]
                val tagName = match.groupValues[1].uppercase()
                val contentStart = match.range.last + 1
                val contentEnd = if (i + 1 < matches.size) matches[i + 1].range.first else rawText.length
                val content = rawText.substring(contentStart, contentEnd)
                    .replace(Regex("^[:\\s-]+"), "")
                    .trim()

                if (content.isEmpty()) continue

                when (tagName) {
                    "IMAGE_PROMPT" -> {
                        val sceneIndex = scenes.size
                        scenes += StoryScene(index = sceneIndex, prompt = content)
                        activeSceneIndex = sceneIndex
                    }

                    "SUMMARY" -> {
                        if (summaryBuilder.isNotEmpty()) summaryBuilder.append(' ')
                        summaryBuilder.append(content)
                    }

                    "NARRATOR" -> segments += makeSegment(SpeakerRole.NARRATOR, content, activeSceneIndex)
                    "MALE_1" -> segments += makeSegment(SpeakerRole.MALE_1, content, activeSceneIndex)
                    "FEMALE_1" -> segments += makeSegment(SpeakerRole.FEMALE_1, content, activeSceneIndex)
                    "MALE_2" -> segments += makeSegment(SpeakerRole.MALE_2, content, activeSceneIndex)
                    "FEMALE_2" -> segments += makeSegment(SpeakerRole.FEMALE_2, content, activeSceneIndex)
                }
            }
        }

        val resolvedSummary = summaryBuilder.toString().trim().ifEmpty {
            segments.take(2).joinToString(" ") { it.text }.take(260)
        }

        return StoryEpisode(
            partNumber = partNumber,
            title = "পর্ব $partNumber • $fallbackTitle",
            rawText = rawText,
            segments = segments,
            scenes = scenes,
            summary = resolvedSummary,
        )
    }

    private fun makeSegment(role: SpeakerRole, text: String, sceneIndex: Int): StorySegment {
        return StorySegment(
            id = "${role.name}_${UUID.randomUUID()}",
            role = role,
            text = text,
            sceneIndex = sceneIndex,
        )
    }
}
