package sy.medpro.watani.data

/** Typed library-storage failure (§3.8, batch 5.1): the library index
 * was unparseable or could not be stored. Raised by the fetchLibrary
 * extraction seam in place of a generic Exception; upstream callers
 * catch Exception either way, so behaviour is unchanged. */
class LibraryStorageException(message: String) : Exception(message)
