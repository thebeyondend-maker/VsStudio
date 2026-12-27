#include "engine.hpp"
#include <algorithm>
#include <cctype>
#include <fstream>
#include <iterator>
#include <stdexcept>
#include <vector>

namespace engine {
namespace {
constexpr std::uintmax_t kMaxSize = 1'000'000;
using Files = std::vector<std::pair<const char*, const char*>>;

// Keep this order in sync with the Kotlin Template enum.
const std::vector<Files> kTemplates = {
    {},
    {{"index.html", "<!doctype html>\n<meta charset=\"utf-8\">\n<link rel=\"stylesheet\" href=\"style.css\">\n<h1>Hello!</h1>\n<script src=\"app.js\"></script>\n"},
     {"style.css", "body { font: 16px system-ui; margin: 2rem; background: #111827; color: #e5e7eb; }\nh1 { color: #60a5fa; }\n"},
     {"app.js", "console.log('Started');\n"}},
    {{"main.lua", "print(\"Hello!\")\n"}},
    {{"main.py", "print('Hello!')\n"}},
    {{"main.c", "#include <stdio.h>\n\nint main(void) {\n    puts(\"Hello!\");\n    return 0;\n}\n"},
     {"Makefile", "main: main.c\n\tcc -Wall -o main main.c\n"}},
    {{"src/main.cpp", "#include <iostream>\n\nint main() {\n    std::cout << \"Hello!\\n\";\n}\n"},
     {"CMakeLists.txt", "cmake_minimum_required(VERSION 3.20)\nproject(app CXX)\nset(CMAKE_CXX_STANDARD 17)\nadd_executable(app src/main.cpp)\n"}},
    {{"src/Main.kt", "fun main() {\n    println(\"Hello!\")\n}\n"}},
    {{"src/Main.java", "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello!\");\n    }\n}\n"}},
    {{"index.html", "<!doctype html>\n<meta charset=\"utf-8\">\n<h1>Hello!</h1>\n<script src=\"app.js\"></script>\n"},
     {"app.js", "console.log('Started');\n"}},
    {{"main.ts", "const message: string = \"Hello!\";\nconsole.log(message);\n"}},
    {{"main.rs", "fn main() {\n    println!(\"Hello!\");\n}\n"}},
    {{"main.go", "package main\n\nimport \"fmt\"\n\nfunc main() {\n    fmt.Println(\"Hello!\")\n}\n"}},
    {{"main.sh", "#!/bin/bash\n\necho \"Hello!\"\n"}},
    {{"main.rb", "puts \"Hello!\"\n"}},
    {{"main.php", "<?php\n\necho \"Hello!\\n\";\n"}},
    {{"main.swift", "print(\"Hello!\")\n"}},
    {{"main.r", "print(\"Hello!\")\n"}},
    {{"Program.cs", "using System;\n\nclass Program\n{\n    static void Main()\n    {\n        Console.WriteLine(\"Hello!\");\n    }\n}\n"}},
};

// Prevent paths from escaping the project directory.
fs::path inside(const fs::path& root, const std::string& rel) {
    const auto base = fs::weakly_canonical(root);
    auto path = fs::weakly_canonical(base / rel);
    const auto r = path.lexically_relative(base);
    if (r.empty() || r == "." || *r.begin() == "..") throw std::runtime_error("Invalid name");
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
    if (fs::exists(path)) throw std::runtime_error("File already exists");
    if (!std::ofstream(path)) throw std::runtime_error("Cannot create file");
}

void createProject(const fs::path& root, const std::string& name, int templ) {
    if (name.find('/') != std::string::npos) throw std::runtime_error("Name cannot contain /");
    const auto& files = kTemplates.at(templ);
    const auto dir = inside(root, name);
    if (!fs::create_directory(dir)) throw std::runtime_error("Project already exists");
    for (const auto& [rel, text] : files) {
        createFile(dir, rel);
        write(dir / rel, text);
    }
}

void remove(const fs::path& base, const std::string& rel) {
    fs::remove_all(inside(base, rel));
}

void rename(const fs::path& base, const std::string& rel, const std::string& name) {
    if (name.find('/') != std::string::npos) throw std::runtime_error("Name cannot contain /");
    const auto from = inside(base, rel);
    const auto parent = from.parent_path().lexically_relative(fs::weakly_canonical(base));
    const auto to = inside(base, (parent / name).string());
    if (fs::exists(to)) throw std::runtime_error("Name already exists");
    fs::rename(from, to);
}

std::string tree(const fs::path& dir, bool recursive) {
    std::string out;
    walk(dir, dir, 0, recursive, out);
    return out;
}

std::string read(const fs::path& file) {
    if (fs::file_size(file) > kMaxSize) throw std::runtime_error("File is too large (over 1 MB)");
    std::ifstream in(file, std::ios::binary);
    if (!in) throw std::runtime_error("Cannot open file");
    std::string data{std::istreambuf_iterator<char>(in), std::istreambuf_iterator<char>()};
    if (data.find('\0') != std::string::npos) throw std::runtime_error("This is a binary file");
    return data;
}

// Write through a temporary file so a failure cannot corrupt the original.
void write(const fs::path& file, const std::string& data) {
    auto tmp = file;
    tmp += ".mide-tmp";
    std::ofstream out(tmp, std::ios::binary | std::ios::trunc);
    out.write(data.data(), static_cast<std::streamsize>(data.size()));
    out.close();
    if (!out) {
        fs::remove(tmp);
        throw std::runtime_error("Cannot save file");
    }
    fs::rename(tmp, file);
}
}  // namespace engine
