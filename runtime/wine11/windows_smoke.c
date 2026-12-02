#include <windows.h>
#include <stdio.h>

int main(void) {
    HMODULE kernel = GetModuleHandleA("kernel32.dll");
    HMODULE ntdll = GetModuleHandleA("ntdll.dll");
    HMODULE user = LoadLibraryA("user32.dll");
    HMODULE advapi = LoadLibraryA("advapi32.dll");
    FARPROC getVersion = kernel ? GetProcAddress(kernel, "GetVersion") : NULL;
    FARPROC messageBox = user ? GetProcAddress(user, "MessageBoxA") : NULL;
    FARPROC regOpen = advapi ? GetProcAddress(advapi, "RegOpenKeyExA") : NULL;
    if (!kernel || !ntdll || !user || !advapi || !getVersion || !messageBox || !regOpen) {
        puts("PCGAME_WINE_DLL_CHECK_FAILED");
        return 2;
    }
    puts("PCGAME_WINE_PE_OK");
    puts("PCGAME_WINE_KERNEL32_NTDLL_USER32_ADVAPI32_OK");
    FreeLibrary(user);
    FreeLibrary(advapi);
    return 0;
}
