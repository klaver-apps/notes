package com.klaver.notes.utils.audio

enum class Status {
    READY,
    PAUSED,
    RECORDING,

    /** Ended by [AudioRecordService.stop]: the recorder can't be used any more. */
    STOPPED,
}
