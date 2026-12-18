package com.shadowbyte.inthistown

import kotlin.random.Random

data class Scene(val beat: String, val caption: String, val narration: String, val place: String, val mood: Int)
data class Story(val title: String, val hero: String, val friend: String, val narration: String, val scenes: List<Scene>, val palette: Int)

object StoryMaker {
    private val names = listOf("Alex", "Mia", "Jay", "Luna", "Noah", "Zoe", "Kai", "Ruby", "Eli", "Nova", "Max", "Ava")
    private val places = listOf("the old neighborhood", "the school hallway", "the town square", "the corner shop", "the rooftop", "the quiet park", "the bus stop", "the abandoned house")
    private val mysteries = listOf(
        Triple("The House That Wasn't There", "a house appeared overnight", "Nobody in town remembered it being there."),
        Triple("The Missing School Bell", "the school bell rang at midnight", "The next morning, every clock in town had stopped."),
        Triple("A Message From Tomorrow", "a phone received a message dated tomorrow", "It knew something that had not happened yet."),
        Triple("The Secret Under the Park", "a strange light blinked beneath the park", "Someone had been leaving clues for years."),
        Triple("The New Neighbor", "a new neighbor knew everyone's secrets", "But nobody had ever seen them arrive.")
    )

    fun make(): Story {
        val r = Random(System.nanoTime())
        val hero = names.random(r)
        var friend = names.random(r)
        while (friend == hero) friend = names.random(r)
        val (title, mystery, twist) = mysteries.random(r)
        val place = places.random(r)
        val complex = r.nextBoolean()
        val beats = if (complex) listOf("HOOK", "SETUP", "DISCOVERY", "CLUE", "SUSPICION", "CHASE", "TWIST", "REVEAL", "CLIFFHANGER")
                    else listOf("HOOK", "SETUP", "DISCOVERY", "CLUE", "TWIST", "REVEAL", "CLIFFHANGER")
        val captions = listOf(
            "$hero noticed something impossible.",
            "The whole town acted like nothing was wrong.",
            "$hero and $friend went to investigate.",
            "A tiny detail changed everything.",
            "Someone was hiding the truth.",
            "They followed the clue through $place.",
            "Then the mystery took a darker turn.",
            twist,
            "And just when they thought it was over..."
        )
        val scenePlaces = listOf("town", place, "street", place, "alley", "park", "house", "square", "street")
        val scenes = beats.mapIndexed { i, beat -> Scene(beat, captions[i], captions[i], scenePlaces[i], i) }
        val narration = "$hero was walking through $place when $mystery. " +
            "$friend said they should stay away, but the two friends followed the clues. " +
            "They found a detail nobody else had noticed. $twist " +
            "The truth was stranger than either of them expected. And then, just before they could tell the town, another message appeared. It said: you were never supposed to find this." 
        return Story(title, hero, friend, narration, scenes, r.nextInt(6))
    }
}
