#pragma once
#include <filesystem>
#include <string>
#include <vector>

// Двигун IDE. Чистий C++17, без Android і JNI.
namespace engine {
namespace fs = std::filesystem;

void createProject(const fs::path& root, const std::string& name, int templ);
void createFile(const fs::path& project, const std::string& rel);
// Записи "глибина\tвідносний/шлях\0"
std::string tree(const fs::path& dir, bool recursive);
void remove(const fs::path& base, const std::string& rel);
void rename(const fs::path& base, const std::string& rel, const std::string& name);
std::string shell(const fs::path& dir, const std::string& command);
std::string search(const fs::path& dir, const std::string& query);
std::vector<int> highlight(const std::u16string& code, bool hashComments, int cursor = -1);
std::u16string smartEdit(const std::u16string& code, int cursor, bool python);
std::string read(const fs::path& file);
void write(const fs::path& file, const std::string& data);
}
