package com.getqxchat.ui.i18n

// Group members beyond the roster: verification in a group and the
// badges members prove there. Drafts for fr, es, ru and pl that need a
// native review.

data class GroupTrustStrings(
    val verified: String,
    val summary: (count: Int, total: Int) -> String,
    val nudge: String,
    val verify: String,
    val isVerified: (String) -> String,
    val notVerified: (String) -> String,
    val explain: (String) -> String,
    val unverify: String,
    /** Said once the words do not match. */
    val denied: String,
)

private val EnglishGroupTrust = GroupTrustStrings(
    verified = "Verified",
    summary = { c, t -> "You verified $c of $t members." },
    nudge = "Verify the others before you share anything sensitive.",
    verify = "Verify safety words",
    isVerified = { "You verified $it in this group." },
    notVerified = { "Not verified yet. Compare 8 words with $it." },
    explain = { "Read these 8 words aloud with $it, in person or on a call. If both screens show the same words, nobody stands between you in this group. $it has a key for this group only: verifying them as a contact does not count here." },
    unverify = "Mark as not verified",
    denied = "The words do not match. Compare them again. If they still differ, someone may stand between you: ask an admin to remove this member.",
)

private val FrenchGroupTrust = GroupTrustStrings(
    verified = "Vérifié",
    summary = { c, t -> "Membres vérifiés : $c sur $t." },
    nudge = "Vérifie les autres avant de partager quoi que ce soit de sensible.",
    verify = "Vérifier les mots de sécurité",
    isVerified = { "Tu as vérifié $it dans ce groupe." },
    notVerified = { "Pas encore vérifié. Compare 8 mots avec $it." },
    explain = { "Lis ces 8 mots à voix haute avec $it, en personne ou en appel. Si les deux écrans affichent les mêmes mots, personne ne s’interpose entre vous dans ce groupe. $it a une clé propre à ce groupe : l’avoir vérifié comme contact ne compte pas ici." },
    unverify = "Marquer comme non vérifié",
    denied = "Les mots ne correspondent pas. Compare-les de nouveau. S’ils diffèrent encore, quelqu’un s’interpose peut-être entre vous : demande à un admin de retirer ce membre.",
)

private val SpanishGroupTrust = GroupTrustStrings(
    verified = "Verificado",
    summary = { c, t -> "Has verificado a $c de $t miembros." },
    nudge = "Verifica a los demás antes de compartir algo delicado.",
    verify = "Verificar palabras de seguridad",
    isVerified = { "Has verificado a $it en este grupo." },
    notVerified = { "Aún sin verificar. Compara 8 palabras con $it." },
    explain = { "Leed en voz alta estas 8 palabras con $it, en persona o en una llamada. Si las dos pantallas muestran las mismas palabras, nadie se interpone entre vosotros en este grupo. $it tiene una clave solo para este grupo: haberlo verificado como contacto no cuenta aquí." },
    unverify = "Marcar como no verificado",
    denied = "Las palabras no coinciden. Compáralas otra vez. Si siguen siendo distintas, puede que alguien se interponga entre vosotros: pide a un admin que quite a este miembro.",
)

private val RussianGroupTrust = GroupTrustStrings(
    verified = "Проверен",
    summary = { c, t -> "Проверено участников: $c из $t." },
    nudge = "Проверьте остальных, прежде чем делиться чем-то важным.",
    verify = "Проверить кодовые слова",
    isVerified = { "$it: проверено тобой в этой группе." },
    notVerified = { "Ещё не проверен. Сравни 8 слов с $it." },
    explain = { "Прочитай эти 8 слов вслух вместе с $it, лично или по звонку. Если на обоих экранах одни и те же слова, между вами в этой группе никого нет. У $it ключ только для этой группы: проверка в контактах здесь не засчитывается." },
    unverify = "Снять отметку о проверке",
    denied = "Слова не совпадают. Сравни их ещё раз. Если они снова отличаются, возможно, между вами кто-то есть: попроси админа удалить этого участника.",
)

private val PolishGroupTrust = GroupTrustStrings(
    verified = "Zweryfikowano",
    summary = { c, t -> "Zweryfikowano $c z $t członków." },
    nudge = "Zweryfikuj pozostałych, zanim udostępnisz coś poufnego.",
    verify = "Zweryfikuj słowa bezpieczeństwa",
    isVerified = { "Zweryfikowano: $it w tej grupie." },
    notVerified = { "Jeszcze bez weryfikacji. Porównaj 8 słów z: $it." },
    explain = { "Przeczytajcie na głos te 8 słów z: $it, osobiście lub podczas rozmowy. Jeśli na obu ekranach są te same słowa, nikt nie stoi między wami w tej grupie. $it ma klucz tylko dla tej grupy: weryfikacja w kontaktach tu się nie liczy." },
    unverify = "Oznacz jako niezweryfikowane",
    denied = "Słowa się nie zgadzają. Porównaj je jeszcze raz. Jeśli nadal się różnią, ktoś może stać między wami: poproś admina o usunięcie tego członka.",
)

/** The group trust strings of a language, beside [Strings] so no language object gains a field. */
val Strings.groupTrust: GroupTrustStrings
    get() = when {
        this === French -> FrenchGroupTrust
        this === Spanish -> SpanishGroupTrust
        this === Russian -> RussianGroupTrust
        this === Polish -> PolishGroupTrust
        else -> EnglishGroupTrust
    }
