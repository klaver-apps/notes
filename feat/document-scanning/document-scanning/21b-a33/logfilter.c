#include <android/log.h>
#include <jni.h>
#include <string.h>

// Drops the lines written by libgui under the tag "ConsumerBase", forwards the others to logd.
static void filter(const struct __android_log_message* m) {
  if (m->tag != NULL && strcmp(m->tag, "ConsumerBase") == 0) return;
  __android_log_logd_logger(m);
}

JNIEXPORT void JNICALL
Java_com_klaver_notes_presentation_view_note_document_scan_NativeLogFilter_install(JNIEnv* env, jclass c) {
  __android_log_set_logger(filter);
}
