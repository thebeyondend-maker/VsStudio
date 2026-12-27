#include "engine.hpp"
#include <algorithm>
#include <cctype>
#include <cstdint>
#include <fstream>
#include <iterator>
#include <stdexcept>
#include <vector>

namespace engine {
namespace {
constexpr std::uintmax_t kMaxSize = 1'000'000;
using Files = std::vector<std::pair<const char*, const char*>>;

const std::vector<Files> kTemplates = {
    {},
    {{"index.html", "<!doctype html>\n<meta charset=\"utf-8\">\n<link rel=\"stylesheet\" href=\"style.css\">\n<h1>Привіт!</h1>\n<script src=\"app.js\"></script>\n"},
     {"style.css", "body { font-family: sans-serif; }\n"},
     {"app.js", "console.log('Старт');\n"}},
    {{"src/Main.kt", "fun main() {\n    println(\"Привіт!\")\n}\n"}},
    {{"main.py", "print('Привіт!')\n"}},
};

fs::path inside(const fs::path& root, const std::string& rel) {
    const auto base = fs::weakly_canonical(root);
    auto path = fs::weakly_canonical(base / rel);
    const auto r = path.lexically_relative(base);
    if (r.empty() || r == "." || *r.begin() == "..") throw std::runtime_error("Некоректна назва");
    return path;
}

std::string lower(std::string s) {
    for (auto& c : s) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return s;
}

void walk(const fs::path& dir, const fs::path& base, int depth, bool recursive, std::string& out) {
    std::vector<fs::directory_entry> items{fs::directory_iterator(dir), fs::directory_iterator()};
    std::sort(items.begin(), items.end(), [](const auto& a, const auto& b) {
        if (a.is_directory() != b.is_directory()) return a.is_directory();
        return lower(a.path().filename().string()) < lower(b.path().filename().string());
    });
    for (const auto& e : items) {
        out += std::to_string(depth) + '\t' + e.path().lexically_relative(base).string() + '\0';
        if (recursive && e.is_directory() && !e.is_symlink())
            walk(e.path(), base, depth + 1, true, out);
    }
}
}  // namespace

void createFile(const fs::path& project, const std::string& rel) {
    const auto path = inside(project, rel);
    fs::create_directories(path.parent_path());
    if (fs::exists(path)) throw std::runtime_error("Файл уже існує");
    if (!std::ofstream(path)) throw std::runtime_error("Не вдалося створити файл");
}

void createProject(const fs::path& root, const std::string& name, int templ) {
    if (name.find('/') != std::string::npos) throw std::runtime_error("Назва не може містити /");
    const auto& files = kTemplates.at(templ);
    const auto dir = inside(root, name);
    if (!fs::create_directory(dir)) throw std::runtime_error("Проєкт уже існує");
    for (const auto& [rel, text] : files) {
        createFile(dir, rel);
        write(dir / rel, text);
    }
}

std::string tree(const fs::path& dir, bool recursive) {
    std::string out;
    walk(dir, dir, 0, recursive, out);
    return out;
}

std::string read(const fs::path& file) {
    if (fs::file_size(file) > kMaxSize) throw std::runtime_error("Файл завеликий (понад 1 МБ)");
    std::ifstream in(file, std::ios::binary);
    if (!in) throw std::runtime_error("Не вдалося відкрити файл");
    std::string data{std::istreambuf_iterator<char>(in), std::istreambuf_iterator<char>()};
    if (data.find('\0') != std::string::npos) throw std::runtime_error("Це бінарний файл");
    return data;
}

// Через тимчасовий файл: збій не зіпсує оригінал
void write(const fs::path& file, const std::string& data) {
    auto tmp = file;
    tmp += ".mide-tmp";
    std::ofstream out(tmp, std::ios::binary | std::ios::trunc);
    out.write(data.data(), static_cast<std::streamsize>(data.size()));
    out.close();
    if (!out) {
        fs::remove(tmp);
        throw std::runtime_error("Не вдалося зберегти файл");
    }
    fs::rename(tmp, file);
}
}  // namespace engine
