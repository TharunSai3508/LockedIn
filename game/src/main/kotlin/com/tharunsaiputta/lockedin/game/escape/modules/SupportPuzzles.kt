package com.tharunsaiputta.lockedin.game.escape.modules

import com.tharunsaiputta.lockedin.game.escape.gen.TextTemplates
import com.tharunsaiputta.lockedin.game.escape.model.Combination
import com.tharunsaiputta.lockedin.game.escape.model.Effect
import com.tharunsaiputta.lockedin.game.escape.model.Flags
import com.tharunsaiputta.lockedin.game.escape.model.ItemUse
import com.tharunsaiputta.lockedin.game.escape.solve.Facts
import com.tharunsaiputta.lockedin.game.escape.solve.Reading
import com.tharunsaiputta.lockedin.game.escape.venue.ItemNoun

/** A puzzle that supplies what another puzzle needs. */
internal sealed interface SupportPuzzle {
    /** The needs it can supply. */
    val supplies: Set<Need.Kind>

    /** What it needs itself, or null if it can always be solved. */
    val needs: Need.Kind?

    fun build(draft: GameDraft, room: RoomDraft, supply: Need): Built

    companion object {
        val byType: Map<PuzzleType, SupportPuzzle> = mapOf(
            PuzzleType.HIDDEN_ITEM to HiddenItem,
            PuzzleType.LOCKED_CONTAINER to LockedContainer,
            PuzzleType.COMBINE_ITEMS to CombineItems,
            PuzzleType.REVEALER to Revealer,
            PuzzleType.CAESAR_NOTE to CaesarNote,
        )

        /** Puts something the player needs in plain sight. */
        fun placeInPlainSight(draft: GameDraft, room: RoomDraft, need: Need) {
            when (need) {
                is Need.Clue -> {
                    val (_, surface) = room.takeSurface()
                    surface.details += TextTemplates.written(draft.rng, need.text)
                    draft.readings += Reading.OnObject(need.id, surface.id)
                }
                is Need.Carried -> {
                    draft.addItem(need.item)
                    room.looseItems += need.item.id
                }
            }
        }
    }
}

/** An item that supplies a need: the needed item itself, or a note with the needed text. */
private class Content(val noun: ItemNoun, val doneFlags: Set<String>, val whatToDo: String)

private fun contentFor(draft: GameDraft, need: Need): Content = when (need) {
    is Need.Carried -> {
        draft.addItem(need.item)
        Content(need.item, setOf(Flags.taken(need.item.id)), "pick up the ${need.item.name}")
    }
    is Need.Clue -> {
        val note = draft.notes.take()
        draft.addItem(note, "${note.description} It reads: \"${need.text}\"")
        draft.readings += Reading.OnItem(need.id, note.id)
        Content(note, setOf(Flags.inspected(note.id)), "read the ${note.name}")
    }
}

/** Something hidden that shows up on a closer look. */
internal data object HiddenItem : SupportPuzzle {
    override val supplies = setOf(Need.Kind.CLUE, Need.Kind.DIAL_CLUE, Need.Kind.KEY, Need.Kind.TOOL, Need.Kind.PART)
    override val needs = null

    override fun build(draft: GameDraft, room: RoomDraft, supply: Need): Built {
        val content = contentFor(draft, supply)
        val (noun, hider) = room.takeHider()
        hider.status = TextTemplates.hidden(draft.rng, content.noun.withArticle, noun.place)
        hider.statusAfter(Flags.taken(content.noun.id), "There is nothing else ${noun.place}.")
        hider.onInspect = Effect(reveals = listOf(content.noun.id))
        return Built(
            need = null,
            solvedFact = Facts.visible(content.noun.id),
            doneFlags = content.doneFlags,
            hints = listOf(
                "Something in ${room.name} hides more than it shows.",
                "Look closely at the ${hider.name}.",
                "In ${room.name}, inspect the ${hider.name}, then ${content.whatToDo}.",
            ),
        )
    }
}

/** A locked box, drawer or similar, that a key opens. */
internal data object LockedContainer : SupportPuzzle {
    override val supplies = setOf(Need.Kind.CLUE, Need.Kind.DIAL_CLUE, Need.Kind.TOOL, Need.Kind.PART)
    override val needs = Need.Kind.KEY

    override fun build(draft: GameDraft, room: RoomDraft, supply: Need): Built {
        val content = contentFor(draft, supply)
        val key = draft.keys.take()
        val (_, container) = room.takeContainer()
        val opened = Flags.used(key.id, container.id)
        container.status = "It is locked."
        container.statusAfter(opened, "It is open.")
        draft.uses += ItemUse(
            itemId = key.id,
            targetId = container.id,
            message = "The ${container.name} opens. Inside is ${content.noun.withArticle}.",
            effect = Effect(reveals = listOf(content.noun.id)),
            spendsItem = true,
        )
        return Built(
            need = Need.Carried(Need.Kind.KEY, key),
            solvedFact = opened,
            doneFlags = content.doneFlags,
            hints = listOf(
                "The ${key.name} must open something.",
                "The ${container.name} in ${room.name} is locked.",
                "In ${room.name}, use the ${key.name} on the ${container.name}, then ${content.whatToDo}.",
            ),
        )
    }
}

/** Two halves that make one working item. One of them lies in plain sight. */
internal data object CombineItems : SupportPuzzle {
    override val supplies = setOf(Need.Kind.KEY, Need.Kind.TOOL)
    override val needs = Need.Kind.PART

    override fun build(draft: GameDraft, room: RoomDraft, supply: Need): Built {
        val whole = (supply as Need.Carried).item
        val parts = checkNotNull(whole.parts) { "${whole.name} has no parts" }
        draft.addItem(whole)
        val (found, loose) = draft.rng.shuffled(listOf(parts.first, parts.second))
        draft.addItem(loose)
        room.looseItems += loose.id
        draft.combinations += Combination(parts.first.id, parts.second.id, whole.id, parts.message)
        val combined = Flags.combined(whole.id)
        return Built(
            need = Need.Carried(Need.Kind.PART, found),
            solvedFact = combined,
            doneFlags = setOf(combined),
            hints = listOf(
                "Two things you can carry belong together.",
                "The ${loose.name} belongs with something else you can find.",
                "Combine the ${parts.first.name} with the ${parts.second.name}.",
            ),
        )
    }
}

/** Hidden writing that the right tool brings out. */
internal data object Revealer : SupportPuzzle {
    override val supplies = setOf(Need.Kind.CLUE, Need.Kind.DIAL_CLUE)
    override val needs = Need.Kind.TOOL

    override fun build(draft: GameDraft, room: RoomDraft, supply: Need): Built {
        val clue = supply as Need.Clue
        val tool = draft.tools.take()
        val (_, surface) = room.takeSurface()
        val used = Flags.used(tool.id, surface.id)
        surface.status = tool.trace
        surface.statusAfter(used, "It now reads: \"${clue.text}\"")
        draft.uses += ItemUse(tool.id, surface.id, "${tool.reveal} It reads: \"${clue.text}\"")
        draft.readings += Reading.InMessage(clue.id, used)
        return Built(
            need = Need.Carried(Need.Kind.TOOL, tool),
            solvedFact = used,
            doneFlags = setOf(used),
            hints = listOf(
                "Some writing only shows with the right tool.",
                "Something is odd about the ${surface.name} in ${room.name}.",
                "In ${room.name}, use the ${tool.name} on the ${surface.name}.",
            ),
        )
    }
}

/** A dial setting in cipher. How far the letters are shifted has to be found elsewhere. */
internal data object CaesarNote : SupportPuzzle {
    override val supplies = setOf(Need.Kind.DIAL_CLUE)
    override val needs = Need.Kind.CLUE

    private const val ALPHABET = 26

    override fun build(draft: GameDraft, room: RoomDraft, supply: Need): Built {
        val dial = checkNotNull((supply as Need.Clue).dial)
        val shift = draft.rng.nextInt(2..9)
        val note = draft.rng.pick(draft.venue.codedNotes)
        val cipher = encode(dial.word, shift)
        draft.addItem(note, "${note.description} It reads: \"${dial.dialName}: $cipher\"")
        room.looseItems += note.id

        // The note replaces the plain clue: now the player needs the cipher and the shift.
        val cipherId = "cipher:${note.id}"
        val shiftClue = Need.Clue("shift:${note.id}", "To read the ${note.name}, move every letter back by $shift.")
        draft.readings += Reading.OnItem(cipherId, note.id)
        draft.neededFor[dial.lockFlag] = setOf(cipherId, shiftClue.id)
        return Built(
            need = shiftClue,
            solvedFact = Facts.knows(cipherId),
            doneFlags = setOf(dial.lockFlag),
            hints = listOf(
                "The ${note.name} is about the ${dial.dialName}, but its letters have been moved.",
                "Move every letter of $cipher back by $shift.",
                "In ${dial.roomName}, set the ${dial.dialName} to ${dial.word}.",
            ),
        )
    }

    fun encode(word: String, shift: Int): String =
        word.uppercase().map { 'A' + (it - 'A' + shift).mod(ALPHABET) }.joinToString("")
}
