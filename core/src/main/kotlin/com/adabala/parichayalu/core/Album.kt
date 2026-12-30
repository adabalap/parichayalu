package com.adabala.parichayalu.core

/**
 * Photos are heavy, so the book holds only a mark for each one and leaves the picture in the database.
 * Whoever really needs the picture (a file, a share, the screen) asks for [full].
 */
object Album {
    const val MARK = "past-photo:" // the word is from when only the history did this
    /** Finds a picture by its mark. The app's database fills this in. */
    @Volatile var open: (String) -> Photo? = { null }
}

/** True for a picture that is kept elsewhere, under its mark. */
val Photo.away: Boolean get() = base64.isEmpty() && uri.startsWith(Album.MARK)
fun Photo.full(): Photo? = if (away) Album.open(uri.removePrefix(Album.MARK)) else this
fun Contact.full(): Contact = if (photo?.away == true) copy(photo = photo.full()) else this
