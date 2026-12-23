#include <jni.h>
#include <android/log.h>
#include <cstdlib>
#include <string>
#include <vector>
#include <cstring>

#define LOG_TAG "WaNodeBridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Provided by embedded arm64-v8a libnode.so (Node.js 20+/24+ nodejs-mobile build).
namespace node {
extern int Start(int argc, char* argv[]);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_lanfilebox_whatsapp_WhatsAppNodeBridge_nativeStartNode(
    JNIEnv* env,
    jobject /* thiz */,
    jstring entryScript,
    jstring dataDir,
    jint port,
    jstring apiKey,
    jstring tmpDir) {
  const char* scriptC = env->GetStringUTFChars(entryScript, nullptr);
  const char* dataC = env->GetStringUTFChars(dataDir, nullptr);
  const char* keyC = env->GetStringUTFChars(apiKey, nullptr);
  const char* tmpC = env->GetStringUTFChars(tmpDir, nullptr);

  // Set required environment variables BEFORE node::Start() executes.
  setenv("HOST", "127.0.0.1", 1);
  setenv("PORT", std::to_string(port).c_str(), 1);
  setenv("DATA_DIR", dataC, 1);
  setenv("API_KEY", keyC, 1);
  setenv("TMPDIR", tmpC, 1);
  setenv("HOME", dataC, 1);
  setenv("PRINT_QR", "false", 1);
  setenv("LOG_LEVEL", "silent", 1);

  std::string arg0 = "node";
  std::string arg1 = scriptC;
  std::vector<char> buf0(arg0.begin(), arg0.end());
  buf0.push_back('\0');
  std::vector<char> buf1(arg1.begin(), arg1.end());
  buf1.push_back('\0');

  char* argv[] = { buf0.data(), buf1.data(), nullptr };
  LOGI("Starting embedded Node.js runtime on 127.0.0.1:%d", port);

  env->ReleaseStringUTFChars(entryScript, scriptC);
  env->ReleaseStringUTFChars(dataDir, dataC);
  env->ReleaseStringUTFChars(apiKey, keyC);
  env->ReleaseStringUTFChars(tmpDir, tmpC);

  return node::Start(2, argv);
}
