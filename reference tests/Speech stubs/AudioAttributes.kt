package android.media
class AudioAttributes {
    class Builder {
        fun setUsage(value: Int) = this
        fun setContentType(value: Int) = this
        fun build() = AudioAttributes()
    }
    companion object { const val USAGE_ASSISTANCE_ACCESSIBILITY = 11; const val CONTENT_TYPE_SPEECH = 1 }
}
