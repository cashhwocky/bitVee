package com.bitdroid.vee

/** Remove generated acting cues, and keep formatting out of the audio path. */
object SpeechText {
    private val cue = Regex(
        """(?i)\*{1,2}\s*(?:talks?|speaks?|smiles?|laughs?|chuckles?|giggles?|sighs?|pauses?|nods?|winks?|clears (?:my|her|his|its) throat|takes a breath|thinking|thinks?|grins?|whispers?|shrugs?)(?:\s+[^*\n]{0,100})?\s*\*{1,2}"""
    )
    fun display(text: String): String = text.replace(cue, "").trim()
    fun spoken(text: String): String = display(text)
        .replace(Regex("""\[([^\]\n]+)\]\(https?://[^)\s]+\)"""), "$1")
        .replace(Regex("""(?m)^\s*#{1,6}\s+"""), "")
        .replace(Regex("""(?m)^\s*[-*+]\s+"""), "")
        .replace(Regex("""\*{1,3}([^*\n]+)\*{1,3}"""), "$1")
        .replace(Regex("""_{1,2}([^_\n]+)_{1,2}"""), "$1")
        .replace(Regex("""\x60+"""), "")
        .replace(Regex("""\*+"""), " ")
        .replace(Regex("""[ \t]+"""), " ")
        .replace(Regex("""\n{2,}"""), "\n").trim()
}
