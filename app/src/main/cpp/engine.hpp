#pragma once
#include <filesystem>
#include <string>

// Двигун IDE. Чистий C++17, без Android і JNI.
namespace engine {
namespace fs = std::filesystem;

void createProject(const fs::path& root, const std::string& name, int templ);
void createFile(const fs::path& project, const std::string& rel);
// Записи "глибина\tвідносний/шлях\0"
std::string tree(const fs::path& dir, bool recursive);
std::string read(const fs::path& file);
void write(const fs::path& file, const std::string& data);
}
