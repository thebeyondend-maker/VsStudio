#include "engine.hpp"

namespace engine {
// Auto indent and bracket pairs. Returns "before\0after" the cursor,
// "\1" to step over an existing bracket, or empty.
std::u16string smartEdit(const std::u16string& s, int cursor, bool py) {
    if (cursor < 1 || cursor > static_cast<int>(s.size())) return {};
    const size_t c = cursor, npos = std::u16string::npos;
    const char16_t typed = s[c - 1], next = c < s.size() ? s[c] : 0;
    const std::u16string open = u"([{", close = u")]}";
    std::u16string before, after;

    if (typed == u'\n') {
        size_t i = c >= 2 ? s.rfind(u'\n', c - 2) : npos;
        i = i == npos ? 0 : i + 1;
        while (i < c - 1 && (s[i] == u' ' || s[i] == u'\t')) before += s[i++];
        const char16_t last = c >= 2 ? s[c - 2] : 0;
        const size_t k = open.find(last);
        if (k != npos && next == close[k]) after = u'\n' + before;
        if (k != npos || (py && last == u':')) before += u"    ";
    } else if (close.find(typed) != npos && next == typed) {
        return u"\1";
    } else {
        const size_t k = open.find(typed);
        if (k != npos && (next == 0 || next == u' ' || next == u'\n' || close.find(next) != npos))
            after = close[k];
    }
    if (before.empty() && after.empty()) return {};
    return before + u'\0' + after;
}
}  // namespace engine
