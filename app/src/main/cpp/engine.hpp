#pragma once
#include <filesystem>
#include <string>
#include <vector>

// IDE engine. Pure C++17, independent from Android and JNI.
namespace engine {
namespace fs = std::filesystem;

void createProject(const fs::path& root, const std::string& name, int templ);
void createFile(const fs::path& project, const std::string& rel);
// Entries use "depth\trelative/path\0".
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
