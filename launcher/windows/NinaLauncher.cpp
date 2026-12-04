#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>
#include <shellapi.h>
#include <array>
#include <charconv>
#include <filesystem>
#include <fstream>
#include <optional>
#include <string>
#include <string_view>
#include <system_error>

namespace {
namespace fs = std::filesystem;
constexpr auto javaDownload = L"https://adoptium.net/temurin/releases/?version=25&os=windows&arch=x64&package=jdk";

std::wstring environment(const wchar_t* name) {
    DWORD length = GetEnvironmentVariableW(name, nullptr, 0);
    if (length == 0) {
        return {};
    }
    std::wstring value(length, L'\0');
    DWORD copied = GetEnvironmentVariableW(name, value.data(), length);
    if (copied >= length) {
        return {};
    }
    value.resize(copied);
    return value;
}

std::optional<fs::path> usableJava(const fs::path& candidate) {
    if (!candidate.is_absolute()) {
        return {};
    }
    std::error_code error;
    auto executable = fs::canonical(candidate, error);
    if (error || !fs::is_regular_file(executable, error)) {
        return {};
    }
    std::ifstream release(executable.parent_path().parent_path() / L"release");
    std::string line;
    constexpr std::string_view prefix = "JAVA_VERSION=\"";
    while (std::getline(release, line)) {
        if (line.starts_with(prefix)) {
            int major = 0;
            auto parsed = std::from_chars(line.data() + prefix.size(), line.data() + line.size(), major);
            if (parsed.ec == std::errc{} && major >= 25) {
                return executable;
            }
            break;
        }
    }
    return {};
}

std::optional<fs::path> findJava(const fs::path& installation) {
    if (auto java = usableJava(fs::path(environment(L"JAVA_HOME")) / L"bin" / L"javaw.exe")) {
        return java;
    }
    auto path = environment(L"PATH");
    std::size_t start = 0;
    while (start < path.size()) {
        auto end = path.find(L';', start);
        auto directory = path.substr(start, end == std::wstring::npos ? end : end - start);
        if (directory.size() >= 2 && directory.front() == L'"' && directory.back() == L'"') {
            directory = directory.substr(1, directory.size() - 2);
        }
        if (auto java = usableJava(fs::path(directory) / L"javaw.exe")) {
            return java;
        }
        if (end == std::wstring::npos) {
            break;
        }
        start = end + 1;
    }
    fs::path programFiles = environment(L"ProgramFiles");
    if (programFiles.is_absolute()) {
        for (auto vendor : {L"Eclipse Adoptium", L"Java", L"Microsoft", L"Amazon Corretto", L"BellSoft"}) {
            std::error_code error;
            auto entry = fs::directory_iterator(programFiles / vendor, error);
            while (!error && entry != fs::directory_iterator()) {
                if (auto java = usableJava(entry->path() / L"bin" / L"javaw.exe")) {
                    return java;
                }
                entry.increment(error);
            }
        }
    }
    return usableJava(installation / L"runtime" / L"bin" / L"javaw.exe");
}

void launchError(const wchar_t* text) {
    MessageBoxW(nullptr, text, L"Nina", MB_OK | MB_ICONERROR);
}
}

int WINAPI wWinMain(HINSTANCE, HINSTANCE, PWSTR, int) {
    std::array<wchar_t, 32768> path{};
    DWORD length = GetModuleFileNameW(nullptr, path.data(), static_cast<DWORD>(path.size()));
    if (length == 0 || length >= path.size()) {
        launchError(L"无法读取 Nina 的安装路径。");
        return 1;
    }
    auto installation = fs::path(path.data()).parent_path();
    auto jar = installation / L"app" / L"Nina.jar";
    std::error_code error;
    if (!fs::is_regular_file(jar, error)) {
        launchError(L"没找到 Nina.jar。请重新运行 NinaSetup.exe。");
        return 1;
    }
    auto java = findJava(installation);
    if (!java) {
        if (MessageBoxW(nullptr, L"Nina 需要 Java 25 或更新版本。是否打开 Java 25 官方下载页？",
                L"Nina 需要 Java", MB_YESNO | MB_ICONINFORMATION) == IDYES) {
            ShellExecuteW(nullptr, L"open", javaDownload, nullptr, nullptr, SW_SHOWNORMAL);
        }
        return 1;
    }
    std::wstring command = L"\"" + java->wstring() + L"\" -jar \"" + jar.wstring() + L"\"";
    STARTUPINFOW startup{};
    startup.cb = sizeof(startup);
    PROCESS_INFORMATION process{};
    if (!CreateProcessW(java->c_str(), command.data(), nullptr, nullptr, FALSE, 0,
            nullptr, installation.c_str(), &startup, &process)) {
        launchError(L"无法启动 Java。请检查 Java 25 的安装后再试。");
        return 1;
    }
    CloseHandle(process.hThread);
    CloseHandle(process.hProcess);
    return 0;
}
