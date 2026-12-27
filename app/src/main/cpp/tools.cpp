#include "engine.hpp"
#include <algorithm>
#include <atomic>
#include <set>
#include <sstream>
#include <thread>
#include <vector>

namespace engine {
// Searches files on all CPU cores. Output: "path:line: text\n"
std::string search(const fs::path& dir, const std::string& query) {
    if (query.empty()) return {};
    std::vector<fs::path> files;
    for (const auto& e : fs::recursive_directory_iterator(dir))
        if (e.is_regular_file() && !e.is_symlink()) files.push_back(e.path());
    std::sort(files.begin(), files.end());

    std::vector<std::string> found(files.size());
    std::atomic<size_t> next{0};
    auto work = [&] {
        for (size_t i; (i = next++) < files.size();) {
            try {
                std::istringstream in(read(files[i]));
                std::string line;
                for (int n = 1, hits = 0; hits < 50 && std::getline(in, line); ++n)
                    if (line.find(query) != std::string::npos) {
                        ++hits;
                        found[i] += files[i].lexically_relative(dir).string() + ':' + std::to_string(n) + ": " + line + '\n';
                    }
            } catch (const std::exception&) {}  // binary or too large: skip
        }
    };
    std::vector<std::thread> pool;
    for (unsigned i = 1; i < std::thread::hardware_concurrency(); ++i) pool.emplace_back(work);
    work();
    for (auto& t : pool) t.join();

    std::string out;
    for (const auto& f : found) out += f;
    return out;
}

// Triples [start, end, kind]: 0 keyword, 1 string, 2 comment, 3 number,
// 4..6 bracket by depth, 7 block around the cursor
std::vector<int> highlight(const std::u16string& s, bool hash, int cursor) {
    static const std::set<std::u16string> keywords = [] {
        std::istringstream in(
            "auto bool break case catch char class const constexpr continue def default delete do double elif else "
            "enum except export extern false False float for from fun function if import in include int let long "
            "namespace new None null nullptr object package private public return short signed sizeof static struct "
            "switch template this throw true True try typedef typename unsigned using val var virtual void when while local then end elseif nil and or not lambda yield async await");
        std::set<std::u16string> set;
        for (std::string w; in >> w;) set.emplace(w.begin(), w.end());
        return set;
    }();
    auto digit = [](char16_t c) { return c >= u'0' && c <= u'9'; };
    auto word = [&](char16_t c) { return digit(c) || c == u'_' || (c | 32) >= u'a' && (c | 32) <= u'z'; };

    std::vector<int> out;
    const size_t n = s.size();
    std::vector<size_t> stack;
    bool found = false;
    auto add = [&](size_t a, size_t b, int kind) { out.insert(out.end(), {int(a), int(b), kind}); };
    for (size_t i = 0; i < n;) {
        const char16_t c = s[i], d = i + 1 < n ? s[i + 1] : 0;
        size_t j = i + 1;
        if ((hash && c == u'#') || (!hash && c == u'/' && d == u'/')) {
            j = std::min(s.find(u'\n', i), n);
            add(i, j, 2);
        } else if (!hash && c == u'/' && d == u'*') {
            const auto end = s.find(u"*/", i + 2);
            j = end == std::u16string::npos ? n : end + 2;
            add(i, j, 2);
        } else if (c == u'"' || c == u'\'') {
            while (j < n && s[j] != c && s[j] != u'\n') j += s[j] == u'\\' ? 2 : 1;
            if (j < n && s[j] == c) ++j;
            j = std::min(j, n);
            add(i, j, 1);
        } else if (word(c)) {
            while (j < n && word(s[j])) ++j;
            if (digit(c)) add(i, j, 3);
            else if (keywords.count(s.substr(i, j - i))) add(i, j, 0);
        } else if (c == u'(' || c == u'[' || c == u'{') {
            stack.push_back(i);
            add(i, j, 4 + int((stack.size() - 1) % 3));
        } else if ((c == u')' || c == u']' || c == u'}') && !stack.empty()) {
            const int open = int(stack.back());
            add(i, j, 4 + int((stack.size() - 1) % 3));
            stack.pop_back();
            if (!found && cursor > open && cursor <= int(i)) {
                add(open, j, 7);
                found = true;
            }
        }
        i = j;
    }
    return out;
}
}  // namespace engine
