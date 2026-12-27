#include <jni.h>
#include "check.h"
#include "engine.hpp"

// Kotlin/C++ bridge. Strings are UTF-8 so emoji remain intact.
namespace {
std::string str(JNIEnv* env, jbyteArray a) {
    std::string s(env->GetArrayLength(a), '\0');
    env->GetByteArrayRegion(a, 0, static_cast<jsize>(s.size()), reinterpret_cast<jbyte*>(&s[0]));
    return s;
}

jbyteArray bytes(JNIEnv* env, const std::string& s) {
    const auto n = static_cast<jsize>(s.size());
    jbyteArray a = env->NewByteArray(n);
    if (a) env->SetByteArrayRegion(a, 0, n, reinterpret_cast<const jbyte*>(s.data()));
    return a;
}

std::u16string u16(JNIEnv* env, jstring s) {
    const jchar* p = env->GetStringChars(s, nullptr);
    std::u16string out(reinterpret_cast<const char16_t*>(p), env->GetStringLength(s));
    env->ReleaseStringChars(s, p);
    return out;
}

void raise(JNIEnv* env, const std::string& message) {
    env->ThrowNew(env->FindClass("java/lang/RuntimeException"), message.c_str());
}

// Convert C++ exceptions to Java exceptions.
template <class F>
auto guard(JNIEnv* env, F f) -> decltype(f()) {
    try {
        return f();
    } catch (const engine::fs::filesystem_error& e) {
        raise(env, e.code().message());
    } catch (const std::exception& e) {
        raise(env, e.what());
    }
    return decltype(f())();
}
}  // namespace

#define API(type, name) extern "C" JNIEXPORT type JNICALL Java_com_mobileide_core_Native_##name

API(void, createProject)(JNIEnv* env, jobject, jbyteArray root, jbyteArray name, jint templ) {
    guard(env, [&] { engine::createProject(str(env, root), str(env, name), templ); });
}
API(void, createFile)(JNIEnv* env, jobject, jbyteArray project, jbyteArray rel) {
    guard(env, [&] { engine::createFile(str(env, project), str(env, rel)); });
}
API(jbyteArray, tree)(JNIEnv* env, jobject, jbyteArray dir, jboolean recursive) {
    return guard(env, [&] { return bytes(env, engine::tree(str(env, dir), recursive)); });
}
API(jbyteArray, read)(JNIEnv* env, jobject, jbyteArray file) {
    return guard(env, [&] { return bytes(env, engine::read(str(env, file))); });
}
API(void, write)(JNIEnv* env, jobject, jbyteArray file, jbyteArray data) {
    guard(env, [&] { engine::write(str(env, file), str(env, data)); });
}

API(void, remove)(JNIEnv* env, jobject, jbyteArray base, jbyteArray rel) {
    guard(env, [&] { engine::remove(str(env, base), str(env, rel)); });
}
API(jbyteArray, search)(JNIEnv* env, jobject, jbyteArray dir, jbyteArray query) {
    return guard(env, [&] { return bytes(env, engine::search(str(env, dir), str(env, query))); });
}
API(jbyteArray, check)(JNIEnv* env, jobject, jbyteArray code, jboolean hash) {
    const auto s = str(env, code);
    char msg[64] = "";
    check_brackets(s.data(), s.size(), hash, msg, sizeof msg);
    return bytes(env, msg);
}
API(jintArray, highlight)(JNIEnv* env, jobject, jstring code, jboolean hash, jint cursor) {
    return guard(env, [&] {
        const auto v = engine::highlight(u16(env, code), hash, cursor);
        jintArray a = env->NewIntArray(static_cast<jsize>(v.size()));
        if (a) env->SetIntArrayRegion(a, 0, static_cast<jsize>(v.size()), v.data());
        return a;
    });
}
API(jstring, smartEdit)(JNIEnv* env, jobject, jstring code, jint cursor, jboolean py) {
    return guard(env, [&] {
        const auto r = engine::smartEdit(u16(env, code), cursor, py);
        return env->NewString(reinterpret_cast<const jchar*>(r.data()), static_cast<jsize>(r.size()));
    });
}
API(void, rename)(JNIEnv* env, jobject, jbyteArray base, jbyteArray rel, jbyteArray name) {
    guard(env, [&] { engine::rename(str(env, base), str(env, rel), str(env, name)); });
}
API(jbyteArray, shell)(JNIEnv* env, jobject, jbyteArray dir, jbyteArray command) {
    return guard(env, [&] { return bytes(env, engine::shell(str(env, dir), str(env, command))); });
}
