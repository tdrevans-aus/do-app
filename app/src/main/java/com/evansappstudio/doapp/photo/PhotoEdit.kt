package com.evansappstudio.doapp.photo

/** What an Edit save does to a reminder's photo. */
sealed interface PhotoEdit {
    /** Leave the photo as it is. */
    data object Keep : PhotoEdit

    /** Use [name] (a file already in the store), or none when null (the photo was removed). */
    data class Set(val name: String?) : PhotoEdit
}
