#include <windows.h>
#include <wchar.h>

int WINAPI wWinMain(HINSTANCE hi, HINSTANCE hp, PWSTR cmd, int show) {
    wchar_t exe[MAX_PATH];
    GetModuleFileNameW(NULL, exe, MAX_PATH);
    wchar_t *slash = wcsrchr(exe, L'\\');
    if (slash) *slash = 0;
    SetCurrentDirectoryW(exe);

    wchar_t java[MAX_PATH], jar[MAX_PATH], vlc[MAX_PATH], cmdline[2048];
    _snwprintf(java, MAX_PATH, L"%ls\\runtime\\bin\\javaw.exe", exe);
    _snwprintf(jar, MAX_PATH, L"%ls\\AniLiberty.jar", exe);
    _snwprintf(vlc, MAX_PATH, L"-Djna.library.path=%ls\\vlc", exe);
    _snwprintf(cmdline, 2048, L"\"%ls\" %ls -jar \"%ls\"", java, vlc, jar);

    STARTUPINFOW si; PROCESS_INFORMATION pi;
    ZeroMemory(&si, sizeof si); si.cb = sizeof si;
    ZeroMemory(&pi, sizeof pi);
    if (!CreateProcessW(NULL, cmdline, NULL, NULL, FALSE, 0, NULL, exe, &si, &pi)) {
        MessageBoxW(NULL, L"Не удалось запустить приложение.\nПроверьте, что папка runtime лежит рядом с AniLiberty.exe.", L"AniLiberty", MB_ICONERROR);
        return 1;
    }
    CloseHandle(pi.hProcess);
    CloseHandle(pi.hThread);
    return 0;
}
