package com.tharunsaiputta.lockedin.game.escape.venue

import com.tharunsaiputta.lockedin.game.escape.model.Door
import com.tharunsaiputta.lockedin.game.escape.model.Effect
import com.tharunsaiputta.lockedin.game.escape.model.EscapeGame
import com.tharunsaiputta.lockedin.game.escape.model.Flags
import com.tharunsaiputta.lockedin.game.escape.model.HintStep
import com.tharunsaiputta.lockedin.game.escape.model.Item
import com.tharunsaiputta.lockedin.game.escape.model.ItemUse
import com.tharunsaiputta.lockedin.game.escape.model.Keypad
import com.tharunsaiputta.lockedin.game.escape.model.LaterDescription
import com.tharunsaiputta.lockedin.game.escape.model.Riddle
import com.tharunsaiputta.lockedin.game.escape.model.Room
import com.tharunsaiputta.lockedin.game.escape.model.RoomObject

/**
 * The curated room that always stays the same, for rehearsals.
 *
 * Painting, small key, desk drawer, UV torch, wall ("rainbow order"), bookshelf, 7419, vault riddle.
 */
object ClassicLab {
    const val ID = "classic_lab"

    private const val STUDY = "study"
    private const val VAULT = "vault"

    private const val PAINTING = "painting"
    private const val DRAWER = "desk-drawer"
    private const val BOOKSHELF = "bookshelf"
    private const val WALL = "wall"

    private const val KEY = "small-key"
    private const val TORCH = "uv-torch"
    private const val NOTE = "note"

    private const val QUESTION = "The more of them you take, the more you leave behind. What are they?"

    private val drawerOpen = Flags.used(KEY, DRAWER)
    private val wallRead = Flags.used(TORCH, WALL)
    private val codeAccepted = Flags.keypadSolved(STUDY)

    val game = EscapeGame(
        id = ID,
        venue = "Abandoned lab",
        rooms = listOf(study(), vault()),
        items = listOf(
            Item(
                id = KEY,
                name = "small key",
                description = "A small brass key, the kind that fits a drawer.",
                synonyms = setOf("key", "brass key"),
            ),
            Item(
                id = TORCH,
                name = "UV torch",
                description = "A torch that gives off a dim violet light.",
                synonyms = setOf("torch", "flashlight", "UV flashlight", "UV light", "UV lamp"),
            ),
            Item(
                id = NOTE,
                name = "note",
                description = "It says: \"Some things only show in the right light.\"",
                synonyms = setOf("paper"),
            ),
        ),
        uses = listOf(
            ItemUse(
                itemId = KEY,
                targetId = DRAWER,
                message = "The drawer opens. Inside are a UV torch and a note.",
                effect = Effect(reveals = listOf(TORCH, NOTE)),
                spendsItem = true,
            ),
            ItemUse(
                itemId = TORCH,
                targetId = WALL,
                message = "Under the violet light, two words glow on the wall: \"Rainbow order\".",
            ),
        ),
        riddle = Riddle(
            question = QUESTION,
            answers = setOf("footsteps", "steps", "footprints"),
            solvedMessage = "The terminal turns green and the hatch unlocks.",
            strongerHint = "Think about what you do, and leave behind, when you walk across sand.",
            exitName = "vault hatch",
        ),
        hints = hints(),
    )

    private fun study() = Room(
        id = STUDY,
        name = "The study",
        description = "A dusty study in an abandoned lab. A keypad door is the only way out.",
        objects = listOf(
            RoomObject(
                id = PAINTING,
                name = "painting",
                description = "A gloomy landscape, hanging crooked. A small key is taped to the back.",
                synonyms = setOf("picture", "landscape"),
                laterDescriptions = listOf(
                    LaterDescription(Flags.taken(KEY), "A gloomy landscape. There is nothing else behind it."),
                ),
                onInspect = Effect(reveals = listOf(KEY)),
            ),
            RoomObject(
                id = DRAWER,
                name = "desk drawer",
                description = "The drawer is locked. It has a small keyhole.",
                synonyms = setOf("desk", "drawer"),
                laterDescriptions = listOf(LaterDescription(drawerOpen, "The drawer is open.")),
            ),
            RoomObject(
                id = BOOKSHELF,
                name = "bookshelf",
                description = "Four books have coloured spines with a number on each: red 7, blue 9, orange 4, green 1.",
                synonyms = setOf("shelf", "books", "book shelf"),
            ),
            RoomObject(
                id = WALL,
                name = "wall",
                description = "A bare wall. The paint looks slightly different in one patch.",
                synonyms = setOf("bare wall", "patch"),
                laterDescriptions = listOf(
                    LaterDescription(wallRead, "You remember the glowing words: \"Rainbow order\"."),
                ),
            ),
            RoomObject(
                id = "keypad-door",
                name = "keypad door",
                description = "A steel door with a keypad. The display has room for 4 digits.",
                synonyms = setOf("keypad", "door", "steel door"),
                laterDescriptions = listOf(
                    LaterDescription(codeAccepted, "The keypad glows green. The door is unlocked."),
                    LaterDescription(Flags.doorOpened(STUDY), "The door stands open. The vault is on the other side."),
                ),
            ),
        ),
        synonyms = setOf("study room"),
        keypad = Keypad(
            code = "7419",
            message = "Click. The door unlocks.",
        ),
        door = Door(
            name = "keypad door",
            unlockedBy = codeAccepted,
            lockedMessage = "The keypad door is locked. It needs a code.",
        ),
    )

    private fun vault() = Room(
        id = VAULT,
        name = "The vault",
        description = "A cold steel vault. A terminal glows beside a hatch in the far wall.",
        objects = listOf(
            RoomObject(
                id = "terminal",
                name = "vault terminal",
                description = "The screen reads: \"$QUESTION\"",
                synonyms = setOf("terminal", "screen", "computer"),
                laterDescriptions = listOf(LaterDescription(Flags.RIDDLE_SOLVED, "The screen is green.")),
            ),
            RoomObject(
                id = "hatch",
                name = "vault hatch",
                description = "A heavy hatch, locked by the terminal. It leads outside.",
                synonyms = setOf("hatch", "exit"),
                laterDescriptions = listOf(
                    LaterDescription(Flags.RIDDLE_SOLVED, "The hatch is unlocked. Fresh air comes through the gap."),
                ),
            ),
        ),
        synonyms = setOf("vault room"),
    )

    /** Steps before the keypad also count as done once the code is accepted, however the player got it. */
    private fun hints() = listOf(
        HintStep(
            doneWhenAny = setOf(Flags.taken(KEY), codeAccepted),
            levels = listOf(
                "Something in the study isn't hanging straight.",
                "Look closely at the painting.",
                "Inspect the painting, then pick up the small key.",
            ),
        ),
        HintStep(
            doneWhenAny = setOf(drawerOpen, codeAccepted),
            levels = listOf(
                "A small key needs a small lock.",
                "The desk has a keyhole.",
                "Use the small key on the desk drawer.",
            ),
        ),
        HintStep(
            doneWhenAny = setOf(Flags.taken(TORCH), codeAccepted),
            levels = listOf(
                "The drawer wasn't empty.",
                "One of the things in the drawer gives light.",
                "Pick up the UV torch.",
            ),
        ),
        HintStep(
            doneWhenAny = setOf(wallRead, codeAccepted),
            levels = listOf(
                "Some things only show in the right light.",
                "One patch of the wall looks different.",
                "Use the UV torch on the wall.",
            ),
        ),
        HintStep(
            doneWhenAny = setOf(codeAccepted),
            levels = listOf(
                "The words on the wall say how to sort something colourful.",
                "Put the numbers on the books in rainbow order: red, orange, green, blue.",
                "Enter the code 7419.",
            ),
        ),
        HintStep(
            doneWhenAny = setOf(Flags.visited(VAULT)),
            levels = listOf(
                "The keypad is green.",
                "The door is unlocked but you still have to go through it.",
                "Open the door, then move to the vault.",
            ),
        ),
        HintStep(
            doneWhenAny = setOf(Flags.RIDDLE_SOLVED),
            levels = listOf(
                "The terminal asks about something everyone does every day.",
                "You make them when you walk.",
                "The answer is footsteps.",
            ),
        ),
        HintStep(
            doneWhenAny = emptySet(),
            levels = listOf("The hatch is unlocked. All that is left is to escape."),
        ),
    )
}
