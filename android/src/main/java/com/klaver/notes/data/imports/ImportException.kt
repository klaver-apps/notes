package com.klaver.notes.data.imports

class ImportException(val textResId: Int, cause: Throwable) : RuntimeException(cause)
