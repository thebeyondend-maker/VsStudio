#include "engine.hpp"
#include <cstdio>
#include <stdexcept>

namespace engine {
namespace {
std::string quote(const std::string& s) {
    std::string q = "'";
    for (char c : s) {
        if (c == '\'') q += "'\\''";
        else q += c;
    }
    return q + "'";
}
}  // namespace

// Runs one command in dir. Output ends with "\1<new directory>".
std::string shell(const fs::path& dir, const std::string& command) {
    const auto script = "cd " + quote(dir.string()) + " && { " + command +
                        "\n} </dev/null 2>&1; printf '\\001%s' \"$PWD\"";
    FILE* pipe = popen(("timeout 15 sh -c " + quote(script)).c_str(), "r");
    if (!pipe) throw std::runtime_error("Cannot start shell");
    std::string out;
    char buf[4096];
    for (size_t n; (n = fread(buf, 1, sizeof buf, pipe)) > 0;)
        if (out.size() < 100'000) out.append(buf, n);
    pclose(pipe);
    return out;
}
}  // namespace engine
