// SPDX-License-Identifier: Apache-2.0
// Experimental Win32 containment broker and development fixtures. Runtime mode is opt-in and not packaged.
#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#define _WIN32_WINNT 0x0A00
#include <winsock2.h>
#include <ws2tcpip.h>
#include <windows.h>
#include <userenv.h>
#include <sddl.h>
#include <aclapi.h>
#include <objbase.h>
#include <filesystem>
#include <algorithm>
#include <cwctype>
#include <iostream>
#include <stdexcept>
#include <string>
#include <vector>

namespace fs = std::filesystem;
static void require(bool ok, const char* stage) {
    if (!ok) {
        DWORD code = GetLastError();
        throw std::runtime_error(std::string(stage) + " (Win32 " + std::to_string(code) + ")");
    }
}
struct Handle {
    HANDLE value = nullptr;
    explicit Handle(HANDLE h = nullptr) : value(h) {}
    ~Handle() { reset(); }
    Handle(const Handle&) = delete;
    Handle& operator=(const Handle&) = delete;
    bool valid() const { return value && value != INVALID_HANDLE_VALUE; }
    void reset() { if (valid()) CloseHandle(value); value = nullptr; }
};
struct Descriptor {
    PSECURITY_DESCRIPTOR value = nullptr;
    explicit Descriptor(const std::wstring& sddl) {
        require(ConvertStringSecurityDescriptorToSecurityDescriptorW(
            sddl.c_str(), SDDL_REVISION_1, &value, nullptr) != FALSE, "security descriptor");
    }
    ~Descriptor() { if (value) LocalFree(value); }
};
static std::wstring sidText(PSID sid) {
    LPWSTR text = nullptr;
    require(ConvertSidToStringSidW(sid, &text) != FALSE, "SID conversion");
    std::wstring result(text);
    LocalFree(text);
    return result;
}
static std::vector<BYTE> tokenInfo(HANDLE token, TOKEN_INFORMATION_CLASS type) {
    DWORD bytes = 0;
    GetTokenInformation(token, type, nullptr, 0, &bytes);
    require(bytes > 0 && GetLastError() == ERROR_INSUFFICIENT_BUFFER, "token information size");
    std::vector<BYTE> result(bytes);
    require(GetTokenInformation(token, type, result.data(), bytes, &bytes) != FALSE, "token information");
    return result;
}
static std::wstring currentUser() {
    Handle token;
    require(OpenProcessToken(GetCurrentProcess(), TOKEN_QUERY, &token.value) != FALSE, "current token");
    auto data = tokenInfo(token.value, TokenUser);
    return sidText(reinterpret_cast<TOKEN_USER*>(data.data())->User.Sid);
}
static std::wstring uniqueName() {
    GUID id{};
    require(SUCCEEDED(CoCreateGuid(&id)), "unique fixture identifier");
    wchar_t buffer[40]{};
    require(StringFromGUID2(id, buffer, 40) > 0, "identifier formatting");
    std::wstring name = L"MusicToastEnhanced.Probe.";
    for (wchar_t ch : std::wstring(buffer))
        if (ch != L'{' && ch != L'}' && ch != L'-') name += ch;
    return name;
}
struct Profile {
    std::wstring name = uniqueName();
    PSID sid = nullptr;
    Profile() {
        HRESULT hr = CreateAppContainerProfile(name.c_str(), L"MTE disposable test",
            L"Isolated security regression fixture", nullptr, 0, &sid);
        if (FAILED(hr)) throw std::runtime_error("CreateAppContainerProfile HRESULT " + std::to_string(hr));
    }
    ~Profile() {
        if (sid) FreeSid(sid);
        if (FAILED(DeleteAppContainerProfile(name.c_str())))
            std::cerr << "AppContainer fixture profile cleanup failed\n";
    }
};
// Read-only OS query. Never create or remove a loopback exemption.
static void verifyNoLoopbackExemption(PSID expected) {
    HMODULE module = LoadLibraryExW(L"FirewallAPI.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32);
    require(module != nullptr, "load system FirewallAPI");
    using Query = DWORD (WINAPI*)(DWORD*, PSID_AND_ATTRIBUTES*);
    auto query = reinterpret_cast<Query>(GetProcAddress(module, "NetworkIsolationGetAppContainerConfig"));
    if (!query) {
        FreeLibrary(module);
        throw std::runtime_error("Loopback exemption query unavailable");
    }
    DWORD count = 0;
    PSID_AND_ATTRIBUTES entries = nullptr;
    DWORD status = query(&count, &entries);
    bool exempt = false;
    bool valid = status == ERROR_SUCCESS && (count == 0 || entries != nullptr);
    if (entries) {
        for (DWORD i = 0; i < count; ++i) {
            PSID sid = entries[i].Sid;
            if (sid && IsValidSid(sid)) {
                if (EqualSid(sid, expected)) exempt = true;
            } else valid = false;
            if (sid) HeapFree(GetProcessHeap(), 0, sid);
        }
        HeapFree(GetProcessHeap(), 0, entries);
    }
    FreeLibrary(module);
    if (!valid) throw std::runtime_error("Read-only loopback exemption query failed: " + std::to_string(status));
    if (exempt) throw std::runtime_error("Unexpected AppContainer loopback exemption");
    std::cout << "OS loopback exemption list: fixture SID absent\n";
}
static std::wstring ownerAcl(const std::wstring& user) {
    return L"D:P(A;;FA;;;SY)(A;;FA;;;" + user + L")";
}
static void setFileAcl(const fs::path& path, const std::wstring& sddl) {
    Descriptor descriptor(sddl);
    PACL acl = nullptr;
    BOOL present = FALSE, defaulted = FALSE;
    require(GetSecurityDescriptorDacl(descriptor.value, &present, &acl, &defaulted)
        && present && acl, "fixture file ACL");
    auto name = path.wstring();
    DWORD result = SetNamedSecurityInfoW(name.data(), SE_FILE_OBJECT,
        DACL_SECURITY_INFORMATION | PROTECTED_DACL_SECURITY_INFORMATION,
        nullptr, nullptr, acl, nullptr);
    if (result != ERROR_SUCCESS) { SetLastError(result); require(false, "set fixture file ACL"); }
}
static void createFixture(const fs::path& path, const std::wstring& sddl, const std::string& data) {
    Descriptor descriptor(sddl);
    SECURITY_ATTRIBUTES security{sizeof(SECURITY_ATTRIBUTES), descriptor.value, FALSE};
    Handle file(CreateFileW(path.c_str(), GENERIC_WRITE, 0, &security, CREATE_NEW,
        FILE_ATTRIBUTE_NORMAL, nullptr));
    require(file.valid(), "create owned fixture file");
    DWORD written = 0;
    require(WriteFile(file.value, data.data(), static_cast<DWORD>(data.size()), &written, nullptr)
        && written == data.size(), "write fixture");
}
static std::string readFixture(const fs::path& path) {
    Handle file(CreateFileW(path.c_str(), GENERIC_READ, FILE_SHARE_READ, nullptr,
        OPEN_EXISTING, FILE_FLAG_OPEN_REPARSE_POINT, nullptr));
    require(file.valid(), "read fixture");
    char buffer[128]{};
    DWORD count = 0;
    require(ReadFile(file.value, buffer, sizeof(buffer), &count, nullptr), "read fixture bytes");
    return std::string(buffer, count);
}
static bool denied(const fs::path& path, DWORD access) {
    Handle file(CreateFileW(path.c_str(), access, FILE_SHARE_READ | FILE_SHARE_WRITE,
        nullptr, OPEN_EXISTING, FILE_FLAG_OPEN_REPARSE_POINT, nullptr));
    return !file.valid() && GetLastError() == ERROR_ACCESS_DENIED;
}
struct Winsock {
    Winsock() {
        WSADATA info{};
        if (WSAStartup(MAKEWORD(2,2), &info) != 0) throw std::runtime_error("WSAStartup");
    }
    ~Winsock() { WSACleanup(); }
};
struct Sock {
    SOCKET value = socket(AF_INET, SOCK_STREAM, IPPROTO_TCP);
    ~Sock() { if (value != INVALID_SOCKET) closesocket(value); }
};
static sockaddr_in loopback(unsigned short port) {
    sockaddr_in address{};
    address.sin_family = AF_INET;
    address.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
    address.sin_port = htons(port);
    return address;
}
// Distinguish an explicit network denial from a finite negative observation.
// No blocking connect: some Windows filtering configurations silently drop packets.
static constexpr int PROBE_NO_COMPLETION = -2;
static int connectResult(SOCKET socket, const sockaddr_in& address) {
    u_long nonblocking = 1;
    if (ioctlsocket(socket, FIONBIO, &nonblocking) != 0) return WSAGetLastError();
    if (connect(socket, reinterpret_cast<const sockaddr*>(&address), sizeof(address)) == 0) return 0;
    int error = WSAGetLastError();
    if (error != WSAEWOULDBLOCK) return error;
    fd_set writable, failed;
    FD_ZERO(&writable); FD_ZERO(&failed);
    FD_SET(socket, &writable); FD_SET(socket, &failed);
    timeval timeout{3, 0};
    int ready = select(0, nullptr, &writable, &failed, &timeout);
    if (ready == 0) return PROBE_NO_COMPLETION;
    if (ready == SOCKET_ERROR) return WSAGetLastError();
    int bytes = sizeof(error);
    if (getsockopt(socket, SOL_SOCKET, SO_ERROR, reinterpret_cast<char*>(&error), &bytes) != 0)
        return WSAGetLastError();
    if (error == 0 && !FD_ISSET(socket, &writable)) return WSAEINVAL;
    return error;
}
static bool listenerReady(SOCKET listener, long milliseconds) {
    fd_set readable;
    FD_ZERO(&readable); FD_SET(listener, &readable);
    timeval timeout{milliseconds / 1000, (milliseconds % 1000) * 1000};
    int result = select(0, &readable, nullptr, nullptr, &timeout);
    require(result != SOCKET_ERROR, "listener readiness");
    return result > 0;
}
static void baseline(SOCKET listener, const sockaddr_in& address) {
    Sock ordinary;
    require(ordinary.value != INVALID_SOCKET, "ordinary socket");
    int result = connectResult(ordinary.value, address);
    if (result != 0) throw std::runtime_error("ordinary loopback baseline failed: " + std::to_string(result));
    require(listenerReady(listener, 3000), "ordinary connection not received");
    SOCKET accepted = accept(listener, nullptr, nullptr);
    require(accepted != INVALID_SOCKET, "accept ordinary connection");
    closesocket(accepted);
}
static bool checkpoint(const fs::path& path, const std::string& value) {
    Handle file(CreateFileW(path.c_str(), GENERIC_WRITE, 0, nullptr,
        TRUNCATE_EXISTING, FILE_FLAG_OPEN_REPARSE_POINT, nullptr));
    if (!file.valid()) return false;
    DWORD written = 0;
    return WriteFile(file.value, value.data(), static_cast<DWORD>(value.size()), &written, nullptr)
        && written == value.size();
}
static int child(const fs::path& input, const fs::path& output, const fs::path& secret,
                 unsigned short port) {
    // Ensure the filtered environment does not leak even a synthetic parent secret.
    SetLastError(ERROR_SUCCESS);
    if (GetEnvironmentVariableW(L"MTE_PROBE_PARENT_ONLY", nullptr, 0) != 0
            || GetLastError() != ERROR_ENVVAR_NOT_FOUND) return 19;
    if (readFixture(input) != "input-only") return 11;
    if (!denied(input, GENERIC_WRITE)) return 12;
    if (!denied(secret, GENERIC_READ)) return 13;
    if (!checkpoint(output, "files-verified")) return 17;
    Winsock network;
    if (!checkpoint(output, "winsock-initialized")) return 18;
    int result;
    {
        Sock connection;
        result = connection.value == INVALID_SOCKET ? WSAGetLastError()
            : connectResult(connection.value, loopback(port));
    } // Close any pending connection before reporting the result.
    if (!checkpoint(output, "files-verified;network-result=" + std::to_string(result))) return 18;
    // Success here means the fixture ran to completion, not that the parent
    // has accepted the network result. The parent decides using listener evidence.
    return 0;
}
struct Attributes {
    std::vector<BYTE> storage;
    LPPROC_THREAD_ATTRIBUTE_LIST value = nullptr;
    explicit Attributes(DWORD count = 2) {
        SIZE_T bytes = 0;
        InitializeProcThreadAttributeList(nullptr, count, 0, &bytes);
        require(bytes > 0, "attribute list size");
        storage.resize(bytes);
        auto list = reinterpret_cast<LPPROC_THREAD_ATTRIBUTE_LIST>(storage.data());
        require(InitializeProcThreadAttributeList(list, count, 0, &bytes), "attribute list");
        value = list;
    }
    ~Attributes() { if (value) DeleteProcThreadAttributeList(value); }
};
static void verifyToken(HANDLE process, PSID expectedSid, HANDLE job) {
    Handle token;
    require(OpenProcessToken(process, TOKEN_QUERY, &token.value), "child token");
    auto ac = tokenInfo(token.value, TokenIsAppContainer);
    require(*reinterpret_cast<DWORD*>(ac.data()) != 0, "child is not AppContainer");
    auto sid = tokenInfo(token.value, TokenAppContainerSid);
    require(EqualSid(reinterpret_cast<TOKEN_APPCONTAINER_INFORMATION*>(sid.data())->TokenAppContainer, expectedSid),
        "unexpected AppContainer SID");
    auto caps = tokenInfo(token.value, TokenCapabilities);
    require(reinterpret_cast<TOKEN_GROUPS*>(caps.data())->GroupCount == 0, "unexpected capabilities");
    auto il = tokenInfo(token.value, TokenIntegrityLevel);
    PSID integrity = reinterpret_cast<TOKEN_MANDATORY_LABEL*>(il.data())->Label.Sid;
    require(*GetSidSubAuthority(integrity, *GetSidSubAuthorityCount(integrity)-1) == SECURITY_MANDATORY_LOW_RID,
        "unexpected integrity level");
    BOOL member = FALSE;
    require(IsProcessInJob(process, job, &member) && member, "child is outside job");
}
// Filter explicit environment rather than inheriting the CI runner's credentials.
// Windows uses the caller's LocalAppData to initialize the AppContainer profile
// and redirects LOCALAPPDATA, TEMP and TMP into that profile on process creation.
static std::wstring requiredEnvironment(const wchar_t* name) {
    DWORD size = GetEnvironmentVariableW(name, nullptr, 0);
    if (!size || size > 32767)
        throw std::runtime_error("Required Windows environment variable unavailable");
    std::wstring value(size, L'\0');
    DWORD copied = GetEnvironmentVariableW(name, value.data(), size);
    require(copied > 0 && copied < size, "read Windows environment variable");
    value.resize(copied);
    return value;
}
static std::wstring childEnvironment() {
    wchar_t windows[MAX_PATH]{}, system[MAX_PATH]{};
    UINT size = GetWindowsDirectoryW(windows, MAX_PATH);
    require(size > 0 && size < MAX_PATH, "Windows directory");
    size = GetSystemDirectoryW(system, MAX_PATH);
    require(size > 0 && size < MAX_PATH, "Windows system directory");
    // Match the narrow Windows/AppContainer bootstrap allowlist. Do not copy
    // arbitrary PATH, USERPROFILE, CI/GitHub variables, proxy or loader settings.
    std::wstring environment;
    auto append = [&](const wchar_t* key, const std::wstring& value) {
        environment += key;
        environment += L'=';
        environment += value;
        environment += L'\0';
    };
    append(L"LOCALAPPDATA", requiredEnvironment(L"LOCALAPPDATA"));
    append(L"PATH", std::wstring(system) + L";" + windows);
    append(L"SystemDrive", fs::path(windows).root_name().wstring());
    append(L"SystemRoot", windows);
    append(L"TEMP", requiredEnvironment(L"TEMP"));
    append(L"TMP", requiredEnvironment(L"TMP"));
    append(L"WINDIR", windows);
    environment += L'\0';
    return environment;
}
static std::wstring quote(const fs::path& path) { return L"\"" + path.wstring() + L"\""; }
static constexpr SIZE_T MiB = 1024ULL * 1024;
static constexpr SIZE_T decoderMemoryLimit = 768 * MiB;
static constexpr SIZE_T fixtureMemoryLimit = 128 * MiB;
static constexpr SIZE_T fixtureOversizeCommit = 160 * MiB;

// Bounded allocation experiment: no arbitrary sizes and no large memory writes.
// Reserve and commit, then immediately release. A positive control outside
// the limited job distinguishes an unavailable host commit budget from the cap.
static DWORD tryCommit(SIZE_T bytes) {
    void* memory = VirtualAlloc(nullptr, bytes, MEM_RESERVE | MEM_COMMIT, PAGE_READWRITE);
    if (!memory) return GetLastError();
    require(VirtualFree(memory, 0, MEM_RELEASE) != FALSE, "release fixture allocation");
    return ERROR_SUCCESS;
}
static bool memoryLimitError(DWORD error) {
    return error == ERROR_NOT_ENOUGH_MEMORY || error == ERROR_COMMITMENT_LIMIT
        || error == ERROR_NOT_ENOUGH_QUOTA || error == ERROR_WORKING_SET_QUOTA
        || error == ERROR_PAGEFILE_QUOTA || error == ERROR_OUTOFMEMORY;
}
static int memoryChild(const fs::path& marker) {
    if (tryCommit(8 * MiB) != ERROR_SUCCESS) return 22;
    DWORD refused = tryCommit(fixtureOversizeCommit);
    if (!memoryLimitError(refused)) {
        checkpoint(marker, "unexpected-commit-result=" + std::to_string(refused));
        return 23;
    }
    if (tryCommit(8 * MiB) != ERROR_SUCCESS) return 24;
    return checkpoint(marker, "commit-denied=" + std::to_string(refused)) ? 0 : 25;
}
// Optional diagnostic channel, inherited only through the explicit Win32 handle
// list. The trusted launcher alone reads stderr; the child gets no host console,
// input stream, job handle, or pipe read end. Do not write unbounded logs to disk.
struct DiagnosticLimit : std::runtime_error {
    DiagnosticLimit() : std::runtime_error("Isolated diagnostic limit exceeded") {}
};
struct ChildExit : std::runtime_error {
    DWORD code;
    std::string diagnostic;
    ChildExit(DWORD c, const std::string& data)
        : std::runtime_error("isolated child rejected a check, exit " + std::to_string(c)),
          code(c), diagnostic(data) {}
};
struct DiagnosticPipe {
    static constexpr size_t limit = 65536;
    Handle reader, writer, nullIn, nullOut;
    std::string data;
    bool closed = false;
    explicit DiagnosticPipe(bool enabled) {
        if (!enabled) return;
        SECURITY_ATTRIBUTES inherit{sizeof(SECURITY_ATTRIBUTES), nullptr, TRUE};
        require(CreatePipe(&reader.value, &writer.value, &inherit, 4096), "create stderr pipe");
        require(SetHandleInformation(reader.value, HANDLE_FLAG_INHERIT, 0), "protect stderr read end");
        nullIn.value = CreateFileW(L"NUL", GENERIC_READ, FILE_SHARE_READ | FILE_SHARE_WRITE,
            &inherit, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, nullptr);
        nullOut.value = CreateFileW(L"NUL", GENERIC_WRITE, FILE_SHARE_READ | FILE_SHARE_WRITE,
            &inherit, OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, nullptr);
        require(nullIn.valid() && nullOut.valid(), "open isolated null streams");
    }
    void drain() {
        if (!reader.valid() || closed) return;
        char buffer[4096];
        for (;;) {
            DWORD available = 0;
            if (!PeekNamedPipe(reader.value, nullptr, 0, nullptr, &available, nullptr)) {
                if (GetLastError() == ERROR_BROKEN_PIPE) { closed = true; return; }
                require(false, "peek isolated diagnostics");
            }
            if (!available) return;
            // Consume no more than one extra byte beyond the limit; reject on overflow.
            DWORD wanted = static_cast<DWORD>(std::min<size_t>(
                std::min<size_t>(available, sizeof(buffer)), limit - data.size() + 1));
            DWORD read = 0;
            if (!ReadFile(reader.value, buffer, wanted, &read, nullptr)) {
                if (GetLastError() == ERROR_BROKEN_PIPE) { closed = true; return; }
                require(false, "read isolated diagnostics");
            }
            if (!read) return;
            if (read > limit - data.size()) throw DiagnosticLimit();
            data.append(buffer, read);
        }
    }
};
static std::string safeDiagnostic(std::string value) {
    if (value.size() > 4096) value.resize(4096);
    for (char& ch : value) {
        unsigned char c = static_cast<unsigned char>(ch);
        if (c < 32 || c >= 127) ch = ' ';
    }
    return value;
}
struct BrokerCancelled : std::runtime_error {
    BrokerCancelled() : std::runtime_error("Java conversion request cancelled") {}
};
static void checkBrokerInput() {
    HANDLE input = GetStdHandle(STD_INPUT_HANDLE);
    if (GetFileType(input) != FILE_TYPE_PIPE)
        throw std::runtime_error("Expected private Java cancellation pipe");
    DWORD available = 0;
    if (!PeekNamedPipe(input, nullptr, 0, nullptr, &available, nullptr)) {
        DWORD error = GetLastError();
        if (error == ERROR_BROKEN_PIPE || error == ERROR_NO_DATA || error == ERROR_PIPE_NOT_CONNECTED)
            throw BrokerCancelled();
        SetLastError(error);
        require(false, "inspect Java cancellation pipe");
    }
    if (available != 0) throw std::runtime_error("Unexpected broker input");
}
static void checkOutput(const fs::path& path, std::uintmax_t limit) {
    WIN32_FILE_ATTRIBUTE_DATA data{};
    require(GetFileAttributesExW(path.c_str(), GetFileExInfoStandard, &data)
        && !(data.dwFileAttributes & (FILE_ATTRIBUTE_DIRECTORY | FILE_ATTRIBUTE_REPARSE_POINT)),
        "isolated output type");
    auto size = (static_cast<std::uintmax_t>(data.nFileSizeHigh) << 32) | data.nFileSizeLow;
    require(size < limit, "isolated output limit");
}
// Query the exact job created by this broker, not a system-wide parent-PID
// snapshot (which can include unrelated or OS-managed processes).
static bool onlyExpectedJobMember(HANDLE job, DWORD expectedPid) {
    // Use a bounded buffer large enough to diagnose unexpected members rather
    // than losing the actual count to ERROR_MORE_DATA in a one-PID buffer.
    constexpr DWORD capacity = 64;
    struct MemberBuffer {
        DWORD assigned;
        DWORD listed;
        ULONG_PTR ids[capacity];
    } members{};
    JOBOBJECT_BASIC_ACCOUNTING_INFORMATION accounting{};
    JOBOBJECT_EXTENDED_LIMIT_INFORMATION limits{};
    BOOL listOk = QueryInformationJobObject(job, JobObjectBasicProcessIdList, &members, sizeof(members), nullptr);
    DWORD listError = listOk ? ERROR_SUCCESS : GetLastError();
    BOOL accountOk = QueryInformationJobObject(job, JobObjectBasicAccountingInformation,
        &accounting, sizeof(accounting), nullptr);
    DWORD accountError = accountOk ? ERROR_SUCCESS : GetLastError();
    BOOL limitsOk = QueryInformationJobObject(job, JobObjectExtendedLimitInformation, &limits, sizeof(limits), nullptr);
    DWORD limitsError = limitsOk ? ERROR_SUCCESS : GetLastError();
    bool exact = listOk && accountOk && limitsOk
        && members.assigned == 1 && members.listed == 1
        && members.ids[0] == static_cast<ULONG_PTR>(expectedPid)
        && accounting.ActiveProcesses == 1 && accounting.TotalProcesses == 1
        && (limits.BasicLimitInformation.LimitFlags & JOB_OBJECT_LIMIT_ACTIVE_PROCESS)
        && limits.BasicLimitInformation.ActiveProcessLimit == 1;
    if (!exact) {
        std::cerr << "Job membership mismatch: expected PID=" << expectedPid
            << " assigned=" << members.assigned << " listed=" << members.listed
            << " listError=" << listError << " active=" << accounting.ActiveProcesses
            << " total=" << accounting.TotalProcesses << " terminated=" << accounting.TotalTerminatedProcesses
            << " accountingError=" << accountError << " activeLimit=" << limits.BasicLimitInformation.ActiveProcessLimit
            << " flags=" << limits.BasicLimitInformation.LimitFlags << " limitsError=" << limitsError << "\n";
        // Never open or manipulate processes outside the exact job list. Only
        // log executable basenames for bounded diagnostics, not full paths.
        if (listOk) for (DWORD i = 0; i < std::min(capacity, members.listed); ++i) {
            if (members.ids[i] > MAXDWORD) continue;
            DWORD pid = static_cast<DWORD>(members.ids[i]);
            Handle member(OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, FALSE, pid));
            wchar_t image[1024]{};
            DWORD length = 1024;
            BOOL inJob = FALSE;
            if (member.valid() && IsProcessInJob(member.value, job, &inJob) && inJob
                    && QueryFullProcessImageNameW(member.value, 0, image, &length)) {
                std::wcerr << L"Job member PID=" << pid << L" image=" << fs::path(image).filename().wstring() << L"\n";
            } else {
                std::cerr << "Job member PID=" << pid << " image unavailable\n";
            }
        }
    }
    return exact;
}
static void launch(const Profile& profile, const fs::path& executable, std::wstring args,
                   const fs::path* holdMarker = nullptr, SIZE_T memoryLimit = decoderMemoryLimit,
                   std::string* diagnostic = nullptr, const fs::path* monitoredOutput = nullptr,
                   std::uintmax_t outputLimit = 0, bool liveCancellationProbe = false) {
    if (monitoredOutput) checkBrokerInput();
    // Job assigned at creation; no window in which untrusted child instructions run outside it.
    Handle job(CreateJobObjectW(nullptr, nullptr));
    require(job.valid(), "job creation");
    JOBOBJECT_EXTENDED_LIMIT_INFORMATION limits{};
    limits.BasicLimitInformation.LimitFlags = JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE
        | JOB_OBJECT_LIMIT_ACTIVE_PROCESS | JOB_OBJECT_LIMIT_PROCESS_MEMORY | JOB_OBJECT_LIMIT_JOB_MEMORY;
    limits.BasicLimitInformation.ActiveProcessLimit = 1;
    limits.ProcessMemoryLimit = memoryLimit;
    limits.JobMemoryLimit = limits.ProcessMemoryLimit;
    require(SetInformationJobObject(job.value, JobObjectExtendedLimitInformation, &limits, sizeof(limits)),
        "job limits");
    DiagnosticPipe pipe(diagnostic != nullptr);
    Attributes attributes(diagnostic ? 4 : 3);
    DWORD childPolicy = PROCESS_CREATION_CHILD_PROCESS_RESTRICTED;
    require(UpdateProcThreadAttribute(attributes.value, 0, PROC_THREAD_ATTRIBUTE_CHILD_PROCESS_POLICY,
        &childPolicy, sizeof(childPolicy), nullptr, nullptr), "prohibit decoder child creation");
    SECURITY_CAPABILITIES capabilities{};
    capabilities.AppContainerSid = profile.sid;
    require(UpdateProcThreadAttribute(attributes.value, 0, PROC_THREAD_ATTRIBUTE_SECURITY_CAPABILITIES,
        &capabilities, sizeof(capabilities), nullptr, nullptr), "AppContainer attributes");
    HANDLE jobs[] = {job.value};
    require(UpdateProcThreadAttribute(attributes.value, 0, PROC_THREAD_ATTRIBUTE_JOB_LIST,
        jobs, sizeof(jobs), nullptr, nullptr), "job attribute");
    STARTUPINFOEXW startup{};
    startup.StartupInfo.cb = sizeof(startup);
    startup.lpAttributeList = attributes.value;
    HANDLE childHandles[] = {pipe.nullIn.value, pipe.nullOut.value, pipe.writer.value};
    if (diagnostic) {
        require(UpdateProcThreadAttribute(attributes.value, 0, PROC_THREAD_ATTRIBUTE_HANDLE_LIST,
            childHandles, sizeof(childHandles), nullptr, nullptr), "diagnostic handle allowlist");
        startup.StartupInfo.dwFlags = STARTF_USESTDHANDLES;
        startup.StartupInfo.hStdInput = childHandles[0];
        startup.StartupInfo.hStdOutput = childHandles[1];
        startup.StartupInfo.hStdError = childHandles[2];
    }
    PROCESS_INFORMATION process{};
    auto command = quote(executable) + L" " + args;
    // Explicit, sorted allowlist; no inherited handles or arbitrary parent environment.
    auto environment = childEnvironment();
    // CREATE_NO_WINDOW still produced a conhost.exe job member in the live
    // AppContainer fixture. DETACHED_PROCESS starts without a console connection;
    // do not combine it with CREATE_NO_WINDOW. The explicit diagnostic handle
    // allowlist remains unchanged. This is not a guarantee against a later
    // AllocConsole by a compromised process, hence retain exact membership checks.
    require(CreateProcessW(executable.c_str(), command.data(), nullptr, nullptr, diagnostic ? TRUE : FALSE,
        EXTENDED_STARTUPINFO_PRESENT | CREATE_SUSPENDED | DETACHED_PROCESS | CREATE_UNICODE_ENVIRONMENT,
        environment.data(), executable.parent_path().c_str(), &startup.StartupInfo, &process),
        "create AppContainer process");
    Handle childProcess(process.hProcess), thread(process.hThread);
    pipe.writer.reset(); // no writer retained by the trusted parent
    pipe.nullIn.reset();
    pipe.nullOut.reset();
    try {
        verifyToken(childProcess.value, profile.sid, job.value);
        PROCESS_MITIGATION_CHILD_PROCESS_POLICY childPolicyActual{};
        require(GetProcessMitigationPolicy(childProcess.value, ProcessChildProcessPolicy,
            &childPolicyActual, sizeof(childPolicyActual)) && childPolicyActual.NoChildProcessCreation
            && !childPolicyActual.AuditNoChildProcessCreation,
            "read back enforced child creation prohibition");
        JOBOBJECT_EXTENDED_LIMIT_INFORMATION actual{};
        require(QueryInformationJobObject(job.value, JobObjectExtendedLimitInformation,
            &actual, sizeof(actual), nullptr), "read back job limits");
        require((actual.BasicLimitInformation.LimitFlags & limits.BasicLimitInformation.LimitFlags)
            == limits.BasicLimitInformation.LimitFlags
            && actual.BasicLimitInformation.ActiveProcessLimit == 1
            && actual.ProcessMemoryLimit == memoryLimit
            && actual.JobMemoryLimit == memoryLimit, "job limits mismatch");
        require(onlyExpectedJobMember(job.value, process.dwProcessId), "exact single job member before resume");
        std::cout << "AppContainer token, exact single job member, child creation prohibition and configured limits verified before resume" << std::endl;
        if (monitoredOutput) checkBrokerInput();
        require(ResumeThread(thread.value) != static_cast<DWORD>(-1), "resume isolated child");
        if (liveCancellationProbe)
            std::cout << "Synthetic live probe PID=" << process.dwProcessId << std::endl;
        if (holdMarker) {
            // Confirm the child has reached the long-running hold branch and is alive.
            // Kill-on-close does not specify a particular process exit code.
            ULONGLONG deadline = GetTickCount64() + 5000;
            bool ready = false;
            do {
                require(WaitForSingleObject(childProcess.value, 0) == WAIT_TIMEOUT,
                    "hold fixture exited before job close");
                try { ready = readFixture(*holdMarker) == "holding"; }
                catch (const std::exception&) { /* writer may still have the file open */ }
                if (!ready) Sleep(20);
            } while (!ready && GetTickCount64() < deadline);
            require(ready, "hold fixture readiness");
            require(WaitForSingleObject(childProcess.value, 0) == WAIT_TIMEOUT, "hold fixture not alive");
            HANDLE closing = job.value;
            require(CloseHandle(closing), "close last job handle");
            job.value = nullptr;
            require(WaitForSingleObject(childProcess.value, 5000) == WAIT_OBJECT_0, "job-close termination");
            DWORD code = STILL_ACTIVE;
            require(GetExitCodeProcess(childProcess.value, &code) && code != STILL_ACTIVE,
                "hold fixture still active");
            require(readFixture(*holdMarker) == "holding", "hold fixture completed normally");
            std::cout << "Job close observed process exit; exit code=" << code << "\n";
        } else {
            ULONGLONG deadline = GetTickCount64() + (monitoredOutput ? 115000 : 15000);
            for (;;) {
                if (monitoredOutput) { checkBrokerInput(); checkOutput(*monitoredOutput, outputLimit); }
                pipe.drain();
                DWORD waited = WaitForSingleObject(childProcess.value, 50);
                if (waited == WAIT_OBJECT_0) break;
                require(waited == WAIT_TIMEOUT, "wait for isolated child");
                if (GetTickCount64() >= deadline)
                    throw std::runtime_error("isolated child deadline");
            }
            if (monitoredOutput) { checkBrokerInput(); checkOutput(*monitoredOutput, outputLimit); }
            pipe.drain();
            if (diagnostic) {
                require(pipe.closed, "isolated stderr writer still open after exit");
                *diagnostic = pipe.data;
            }
            DWORD code = 0;
            require(GetExitCodeProcess(childProcess.value, &code), "probe exit status");
            if (code != 0) throw ChildExit(code, pipe.data);
        }
    } catch (...) {
        // In the dedicated live-cancellation regression, prove the exact child
        // is alive and is the only member of our own job at EOF, not merely
        // that some process once wrote a readiness marker.
        bool cancellationCaught = false, verifiedLive = false;
        if (liveCancellationProbe) {
            try { throw; }
            catch (const BrokerCancelled&) {
                cancellationCaught = true;
                verifiedLive = WaitForSingleObject(childProcess.value, 0) == WAIT_TIMEOUT
                    && onlyExpectedJobMember(job.value, process.dwProcessId);
            }
            catch (...) {}
        }
        // Closing the non-inherited last job handle kills members; wait before touching fixtures.
        job.reset();
        // Do not report cooperative cancellation as successful unless the actual
        // child has exited. Preserve the error if cleanup cannot be confirmed.
        require(WaitForSingleObject(childProcess.value, 5000) == WAIT_OBJECT_0,
            "isolated child termination after failure");
        DWORD exitCode = STILL_ACTIVE;
        require(GetExitCodeProcess(childProcess.value, &exitCode), "read terminated child status");
        // A signaled process handle is the authoritative termination observation;
        // the numeric exit code alone is not a reliable lifetime test.
        std::cout << "Native child handle signaled after job close; exit code=" << exitCode << std::endl;
        if (cancellationCaught) {
            require(verifiedLive, "live cancellation exact job membership");
            std::cout << "Native cancellation: exact single live job member at pipe EOF, then handle signaled" << std::endl;
        }
        throw;
    }
}
struct Fixture {
    fs::path root;
    std::vector<fs::path> created;
    explicit Fixture(const std::wstring& user, const std::wstring& package) {
        root = fs::temp_directory_path() / uniqueName();
        Descriptor desc(ownerAcl(user) + L"(A;;GRGX;;;" + package + L")");
        SECURITY_ATTRIBUTES sa{sizeof(SECURITY_ATTRIBUTES), desc.value, FALSE};
        require(CreateDirectoryW(root.c_str(), &sa), "create private test directory");
    }
    ~Fixture() {
        // No recursive deletion and no re-use of an existing directory.
        for (const auto& file : created) {
            if (!DeleteFileW(file.c_str()) && GetLastError() != ERROR_FILE_NOT_FOUND)
                std::cerr << "Fixture file preserved after cleanup failure\n";
        }
        if (!RemoveDirectoryW(root.c_str())) std::cerr << "Fixture directory preserved after cleanup failure\n";
    }
    fs::path make(const std::wstring& name, const std::wstring& sddl, const std::string& data) {
        auto p = root / name;
        createFixture(p, sddl, data);
        created.push_back(p);
        return p;
    }
};
// Development-only codec fixture: copy only fixed synthetic files and native
// decoder resources from the verified extraction directory. Never change ACLs
// on the source directory, the original decoder or a user's media library.
static void copyOwned(Fixture& fixture, const fs::path& source,
                      const fs::path& destination, const std::wstring& acl) {
    DWORD attributes = GetFileAttributesW(source.c_str());
    require(attributes != INVALID_FILE_ATTRIBUTES
        && !(attributes & (FILE_ATTRIBUTE_DIRECTORY | FILE_ATTRIBUTE_REPARSE_POINT)),
        "ordinary source fixture");
    require(CopyFileW(source.c_str(), destination.c_str(), TRUE), "copy owned codec fixture");
    fixture.created.push_back(destination);
    setFileAcl(destination, acl);
}
static void copyResult(const fs::path& source, const fs::path& destination) {
    DWORD attributes = GetFileAttributesW(source.c_str());
    require(attributes != INVALID_FILE_ATTRIBUTES
        && !(attributes & (FILE_ATTRIBUTE_DIRECTORY | FILE_ATTRIBUTE_REPARSE_POINT)),
        "ordinary codec output");
    auto bytes = fs::file_size(source);
    require(bytes > 44 && bytes <= 8ULL * 1024 * 1024, "synthetic codec output size");
    require(CopyFileW(source.c_str(), destination.c_str(), TRUE), "copy synthetic result for Java validation");
}
static fs::path copyDecoder(Fixture& fixture, const fs::path& bundled,
                            const std::wstring& readAcl, bool runtime) {
    std::uintmax_t total = 0;
    unsigned count = 0;
    // The calling JVM has checked the complete archive SHA-256 before extraction.
    for (const auto& member : fs::directory_iterator(bundled.parent_path())) {
        if (runtime) checkBrokerInput();
        if (++count > 256) throw std::runtime_error("Too many native test resources");
        auto name = member.path().filename().wstring();
        auto ext = member.path().extension().wstring();
        for (auto& ch : ext) ch = static_cast<wchar_t>(std::towlower(ch));
        if (name != L"ffmpeg.exe" && ext != L".dll") continue;
        DWORD attrs = GetFileAttributesW(member.path().c_str());
        require(attrs != INVALID_FILE_ATTRIBUTES
            && !(attrs & (FILE_ATTRIBUTE_DIRECTORY | FILE_ATTRIBUTE_REPARSE_POINT)),
            "ordinary native resource");
        auto bytes = fs::file_size(member.path());
        if (!bytes || bytes > 512ULL * 1024 * 1024 - total)
            throw std::runtime_error("Native fixture size limit");
        total += bytes;
        copyOwned(fixture, member.path(), fixture.root / name, readAcl);
    }
    auto executable = fixture.root / L"ffmpeg.exe";
    require(fs::is_regular_file(executable), "copied bundled FFmpeg");
    return executable;
}
static int codecProbe(const fs::path& bundled, const fs::path& testRoot) {
    if (!bundled.is_absolute() || !testRoot.is_absolute()
        || bundled.filename() != L"ffmpeg.exe" || !fs::is_directory(testRoot))
        throw std::runtime_error("Expected verified decoder and synthetic fixture directory");
    Profile profile;
    verifyNoLoopbackExemption(profile.sid);
    auto user = currentUser(), package = sidText(profile.sid), acl = ownerAcl(user);
    auto readAcl = acl + L"(A;;GRGX;;;" + package + L")";
    auto writeAcl = acl + L"(A;;GRGW;;;" + package + L")S:(ML;;NW;;;LW)";
    Fixture fixture(user, package);
    auto executable = copyDecoder(fixture, bundled, readAcl, false);
    auto convert = [&](const fs::path& input, const fs::path& output,
                       const std::wstring& format, bool pcm) {
        std::wstring args = L"-nostdin -loglevel error -y -max_alloc 67108864 -hwaccel none -threads 1"
            L" -probesize 8388608 -analyzeduration 10000000 -protocol_whitelist file"
            L" -format_whitelist " + format + L" -f " + format;
        if (format == L"mov") args += L" -enable_drefs 0 -use_absolute_path 0";
        args += L" -i " + quote(input)
            + L" -map 0:a:0 -vn -sn -dn -map_metadata -1 -map_chapters -1 -ac 2 -ar 44100 -t 2";
        args += pcm ? L" -c:a pcm_s16le -threads 1 -f wav"
                    : L" -c:a vorbis -strict -2 -q:a 5 -threads 1 -f ogg";
        args += L" -fs 8388608 " + quote(output);
        std::string diagnostic;
        try {
            launch(profile, executable, args, nullptr, decoderMemoryLimit, &diagnostic);
        } catch (const ChildExit& e) {
            // Fixed synthetic fixtures only. Avoid emitting raw control sequences.
            std::cerr << "Isolated FFmpeg error: " << safeDiagnostic(e.diagnostic) << "\n";
            throw;
        }
    };
    auto invalid = fixture.make(L"invalid.ogg", readAcl, "not an audio stream");
    auto rejectedOutput = fixture.make(L"invalid-output.wav", writeAcl, "");
    bool rejected = false;
    try {
        convert(invalid, rejectedOutput, L"ogg", true);
    } catch (const ChildExit& e) {
        rejected = e.code != 0 && !e.diagnostic.empty();
    }
    require(rejected && fs::file_size(rejectedOutput) == 0,
        "invalid isolated media must fail with captured diagnostics and no output");
    std::cout << "Bundled FFmpeg rejected invalid OGG inside AppContainer; bounded stderr captured\n";
    fs::path lastOgg;
    for (const std::wstring extension : {L"mp3", L"mp4", L"mov"}) {
        auto filename = L"input." + extension;
        auto input = fixture.root / filename;
        auto src = testRoot / filename;
        DWORD attrs = GetFileAttributesW(src.c_str());
        require(attrs != INVALID_FILE_ATTRIBUTES
            && !(attrs & (FILE_ATTRIBUTE_DIRECTORY | FILE_ATTRIBUTE_REPARSE_POINT)),
            "ordinary synthetic media");
        require(fs::file_size(src) > 0 && fs::file_size(src) <= 8ULL * 1024 * 1024,
            "synthetic media size");
        copyOwned(fixture, src, input, readAcl);
        auto output = fixture.make(L"out-" + extension + L".ogg", writeAcl, "");
        convert(input, output, extension == L"mp3" ? L"mp3" : L"mov", false);
        copyResult(output, testRoot / output.filename());
        lastOgg = output;
        std::wcout << L"Bundled FFmpeg AppContainer conversion completed: " << extension << L" to Vorbis\n";
    }
    // Use a separate read-only copy of generated Vorbis for the PCM path.
    auto imported = fixture.root / L"imported.ogg";
    copyOwned(fixture, lastOgg, imported, readAcl);
    auto wave = fixture.make(L"out-pcm.wav", writeAcl, "");
    convert(imported, wave, L"ogg", true);
    copyResult(wave, testRoot / wave.filename());
    verifyNoLoopbackExemption(profile.sid);
    std::cout << "Bundled FFmpeg AppContainer PCM conversion completed; outputs pending Java validation\n";
    return 0;
}
// Runtime experiment only: the Java converter passes its own generated paths.
// No general command broker, no ACL changes on original media or Java files.
static LARGE_INTEGER checkedFile(HANDLE handle, const char* stage) {
    BY_HANDLE_FILE_INFORMATION info{};
    LARGE_INTEGER size{};
    require(GetFileType(handle) == FILE_TYPE_DISK && GetFileInformationByHandle(handle, &info)
        && !(info.dwFileAttributes & (FILE_ATTRIBUTE_DIRECTORY | FILE_ATTRIBUTE_REPARSE_POINT))
        && info.nNumberOfLinks == 1 && GetFileSizeEx(handle, &size), stage);
    return size;
}
static void copyBounded(HANDLE source, HANDLE destination, std::uintmax_t expected, std::uintmax_t limit) {
    char buffer[65536];
    std::uintmax_t total = 0;
    for (;;) {
        checkBrokerInput();
        DWORD count = 0;
        require(ReadFile(source, buffer, sizeof(buffer), &count, nullptr), "read isolated copy");
        if (!count) break;
        if (count > limit - total || count > expected - total)
            throw std::runtime_error("Isolated copy exceeded expected size");
        DWORD written = 0;
        require(WriteFile(destination, buffer, count, &written, nullptr) && written == count,
            "write isolated copy");
        total += count;
    }
    require(total == expected && SetEndOfFile(destination), "isolated copy length");
}
static int runtimeConvert(const fs::path& bundled, const fs::path& input, const fs::path& output,
                          const std::wstring& format, const std::wstring& encoding) {
    checkBrokerInput();
    bool pcm = encoding == L"pcm";
    const std::vector<std::wstring> formats{L"ogg", L"mp3", L"wav", L"mov", L"aac", L"flac", L"aiff", L"asf", L"matroska"};
    if (std::find(formats.begin(), formats.end(), format) == formats.end()
        || (!pcm && encoding != L"vorbis") || !bundled.is_absolute() || !input.is_absolute()
        || !output.is_absolute() || bundled.filename() != L"ffmpeg.exe"
        || input == output || input.parent_path() != output.parent_path()
        || input.parent_path().filename().wstring().rfind(L"mte-audio-session-", 0) != 0
        || input.filename().wstring().rfind(L"mte-input-", 0) != 0
        || output.filename().wstring().rfind(L"mte-audio-", 0) != 0
        || output.extension() != (pcm ? L".wav" : L".ogg"))
        throw std::runtime_error("Invalid generated conversion request");
    // Open only the existing generated files; disallow final reparse points,
    // extra hard links, source mutation and replacement while handles are open.
    Handle original(CreateFileW(input.c_str(), GENERIC_READ, FILE_SHARE_READ, nullptr,
        OPEN_EXISTING, FILE_FLAG_OPEN_REPARSE_POINT, nullptr));
    Handle result(CreateFileW(output.c_str(), GENERIC_WRITE, FILE_SHARE_READ | FILE_SHARE_WRITE, nullptr,
        OPEN_EXISTING, FILE_FLAG_OPEN_REPARSE_POINT, nullptr));
    require(original.valid() && result.valid(), "open generated conversion paths");
    auto inputSize = checkedFile(original.value, "input handle").QuadPart;
    auto outputSize = checkedFile(result.value, "output handle").QuadPart;
    constexpr std::uintmax_t inputLimit = 256ULL * MiB;
    std::uintmax_t limit = pcm ? inputLimit : 128ULL * MiB;
    require(inputSize > 0 && static_cast<std::uintmax_t>(inputSize) <= inputLimit && outputSize == 0,
        "generated input/output size");
    Profile profile;
    verifyNoLoopbackExemption(profile.sid);
    auto user = currentUser(), package = sidText(profile.sid), acl = ownerAcl(user);
    auto readAcl = acl + L"(A;;GRGX;;;" + package + L")";
    auto writeAcl = acl + L"(A;;GRGW;;;" + package + L")S:(ML;;NW;;;LW)";
    Fixture fixture(user, package);
    auto executable = copyDecoder(fixture, bundled, readAcl, true);
    auto isolatedInput = fixture.make(L"input.media", readAcl, "");
    {
        Handle destination(CreateFileW(isolatedInput.c_str(), GENERIC_WRITE, 0, nullptr,
            OPEN_EXISTING, FILE_FLAG_OPEN_REPARSE_POINT, nullptr));
        require(destination.valid(), "open generated isolated input");
        copyBounded(original.value, destination.value, static_cast<std::uintmax_t>(inputSize), inputLimit);
    }
    auto isolatedOutput = fixture.make(pcm ? L"output.wav" : L"output.ogg", writeAcl, "");
    std::wstring args = L"-nostdin -loglevel error -y -max_alloc 67108864 -hwaccel none -threads 1"
        L" -probesize 8388608 -analyzeduration 10000000 -protocol_whitelist file"
        L" -format_whitelist " + format + L" -f " + format;
    if (format == L"mov") args += L" -enable_drefs 0 -use_absolute_path 0";
    args += L" -i " + quote(isolatedInput)
        + L" -map 0:a:0 -vn -sn -dn -map_metadata -1 -map_chapters -1 -ac 2 -ar 44100 -t 7201";
    args += pcm ? L" -c:a pcm_s16le -threads 1 -f wav"
                : L" -c:a vorbis -strict -2 -q:a 5 -threads 1 -f ogg";
    args += L" -fs " + std::to_wstring(limit) + L" " + quote(isolatedOutput);
    std::string diagnostic;
    try {
        launch(profile, executable, args, nullptr, decoderMemoryLimit, &diagnostic, &isolatedOutput, limit);
    } catch (const ChildExit& e) {
        std::cerr << "FFmpeg exit " << e.code << ": " << safeDiagnostic(e.diagnostic) << "\n";
        return 1;
    }
    checkBrokerInput();
    verifyNoLoopbackExemption(profile.sid);
    Handle converted(CreateFileW(isolatedOutput.c_str(), GENERIC_READ, FILE_SHARE_READ, nullptr,
        OPEN_EXISTING, FILE_FLAG_OPEN_REPARSE_POINT, nullptr));
    require(converted.valid(), "open isolated result");
    auto length = checkedFile(converted.value, "isolated result handle").QuadPart;
    require(length > 44 && static_cast<std::uintmax_t>(length) < limit - 65536, "isolated result size");
    copyBounded(converted.value, result.value, static_cast<std::uintmax_t>(length), limit);
    checkBrokerInput();
    return 0;
}
// Deliberately long-running synthetic child for an end-to-end pipe cancellation
// regression. Never execute arbitrary user commands. Java creates the test root,
// waits for the child's marker, then closes the broker's stdin.
static int cancellationProbe() {
    checkBrokerInput();
    bool cancelled = false;
    fs::path directory;
    {
        Profile profile;
        verifyNoLoopbackExemption(profile.sid);
        auto user = currentUser(), package = sidText(profile.sid), acl = ownerAcl(user);
        Fixture fixture(user, package);
        directory = fixture.root;
        wchar_t self[32768]{};
        DWORD length = GetModuleFileNameW(nullptr, self, 32768);
        require(length > 0 && length < 32768, "cancellation fixture executable");
        auto executable = fixture.root / L"probe.exe";
        copyOwned(fixture, fs::path(self), executable, acl + L"(A;;GRGX;;;" + package + L")");
        auto marker = fixture.make(L"hold.txt", acl + L"(A;;GRGW;;;" + package + L")S:(ML;;NW;;;LW)", "");
        std::string diagnostic;
        try {
            // Same cancellation loop, job teardown and output checks as runtimeConvert.
            launch(profile, executable, L"--hold " + quote(marker), nullptr,
                decoderMemoryLimit, &diagnostic, &marker, 1024, true);
        } catch (const BrokerCancelled&) {
            require(readFixture(marker) == "holding", "cancelled child did not reach hold or completed normally");
            cancelled = true;
        }
        require(cancelled, "expected cancellation of live child");
    }
    // Both RAII destructors have run. Directory must be gone; a cleanup
    // warning is also treated as failure by the Java regression.
    require(!fs::exists(directory), "cancelled native fixture remains");
    std::cout << "Live AppContainer child terminated on broker stdin EOF; native fixture removed" << std::endl;
    return 42; // explicit test-only cancellation status
}
#ifndef MTE_RUNTIME_ONLY
// Fixed synthetic executable only. Attempt to create our own trusted probe in
// suspended state. The positive control never resumes it, and even an
// unexpected successful isolated creation is stopped via its returned handle.
static DWORD childCreationAttempt() {
    wchar_t self[32768]{};
    DWORD length = GetModuleFileNameW(nullptr, self, 32768);
    require(length > 0 && length < 32768, "child creation fixture path");
    fs::path executable(self);
    auto command = quote(executable) + L" --child-start-control";
    STARTUPINFOW startup{};
    startup.cb = sizeof(startup);
    PROCESS_INFORMATION process{};
    if (!CreateProcessW(executable.c_str(), command.data(), nullptr, nullptr, FALSE,
            CREATE_SUSPENDED | DETACHED_PROCESS, nullptr, executable.parent_path().c_str(),
            &startup, &process)) return GetLastError();
    Handle childHandle(process.hProcess), thread(process.hThread);
    require(TerminateProcess(childHandle.value, 97), "stop suspended synthetic creation control");
    require(WaitForSingleObject(childHandle.value, 5000) == WAIT_OBJECT_0,
        "synthetic creation control exited");
    return ERROR_SUCCESS;
}
static int childCreationProbe() {
    PROCESS_MITIGATION_CHILD_PROCESS_POLICY policy{};
    require(GetProcessMitigationPolicy(GetCurrentProcess(), ProcessChildProcessPolicy,
        &policy, sizeof(policy)) && policy.NoChildProcessCreation
        && !policy.AuditNoChildProcessCreation, "child creation policy inside isolated process");
    DWORD result = childCreationAttempt();
    // Require an explicit access/policy rejection. Do not count file-not-found,
    // a timeout, or arbitrary setup errors as a successful denial.
    if (result != ERROR_CHILD_PROCESS_BLOCKED && result != ERROR_ACCESS_DENIED) return 31;
    std::string evidence = "child-creation-denied=" + std::to_string(result);
    DWORD written = 0;
    require(WriteFile(GetStdHandle(STD_ERROR_HANDLE), evidence.data(),
        static_cast<DWORD>(evidence.size()), &written, nullptr)
        && written == evidence.size(), "child creation checkpoint");
    return 0;
}
#endif
int wmain(int argc, wchar_t** argv) {
    try {
#ifdef MTE_RUNTIME_ONLY
        // Candidate executable has exactly one entry point; no diagnostic,
        // arbitrary-command or synthetic fixture switches in its dispatch.
        if (argc == 7 && std::wstring(argv[1]) == L"--convert")
            return runtimeConvert(argv[2], argv[3], argv[4], argv[5], argv[6]);
        return 2;
#else
        if (argc == 2 && std::wstring(argv[1]) == L"--child-start-control") return 99;
        if (argc == 2 && std::wstring(argv[1]) == L"--deny-child") return childCreationProbe();
        if (argc == 3 && std::wstring(argv[1]) == L"--hold") {
            if (!checkpoint(argv[2], "holding")) return 21;
            Sleep(60000);
            checkpoint(argv[2], "finished");
            return 99;
        }
        if (argc == 2 && std::wstring(argv[1]) == L"--diagnostic-child") {
            HANDLE error = GetStdHandle(STD_ERROR_HANDLE);
            const char marker[] = "MTE isolated diagnostic";
            DWORD written = 0;
            if (!WriteFile(error, marker, sizeof(marker) - 1, &written, nullptr)
                    || written != sizeof(marker) - 1) return 26;
            // stdin is NUL, not the broker's input pipe.
            char byte = 0;
            DWORD received = 1;
            if (!ReadFile(GetStdHandle(STD_INPUT_HANDLE), &byte, 1, &received, nullptr)
                    || received != 0) return 27;
            return 28; // deliberate nonzero result
        }
        if (argc == 2 && std::wstring(argv[1]) == L"--diagnostic-overflow") {
            char buffer[4096];
            for (char& ch : buffer) ch = 'x';
            for (unsigned i = 0; i < 17; ++i) {
                DWORD written = 0;
                if (!WriteFile(GetStdHandle(STD_ERROR_HANDLE), buffer, sizeof(buffer), &written, nullptr)
                        || written != sizeof(buffer)) return 29;
            }
            return 30;
        }
        if (argc == 3 && std::wstring(argv[1]) == L"--memory-child") return memoryChild(argv[2]);
        if (argc == 6 && std::wstring(argv[1]) == L"--child")
            return child(argv[2], argv[3], argv[4], static_cast<unsigned short>(std::stoul(argv[5])));
        if (argc == 2 && std::wstring(argv[1]) == L"--cancel-probe") return cancellationProbe();
        if (argc == 7 && std::wstring(argv[1]) == L"--convert")
            return runtimeConvert(argv[2], argv[3], argv[4], argv[5], argv[6]);
        if (argc == 4 && std::wstring(argv[1]) == L"--codec-probe")
            return codecProbe(argv[2], argv[3]);
        if (argc != 1) return 2;
        // A non-secret marker, scoped to this disposable process.
        require(SetEnvironmentVariableW(L"MTE_PROBE_PARENT_ONLY", L"synthetic-marker") != FALSE,
            "set parent-only fixture marker");
        Profile profile;
        verifyNoLoopbackExemption(profile.sid);
        auto user = currentUser(), package = sidText(profile.sid), acl = ownerAcl(user);
        auto readAcl = acl + L"(A;;GRGX;;;" + package + L")";
        Fixture fixture(user, package);
        wchar_t self[32768]{};
        DWORD length = GetModuleFileNameW(nullptr, self, 32768);
        require(length > 0 && length < 32768, "fixture executable path");
        auto executable = fixture.root / L"probe.exe";
        require(CopyFileW(self, executable.c_str(), TRUE), "copy trusted fixture executable");
        fixture.created.push_back(executable);
        setFileAcl(executable, readAcl);
        auto input = fixture.make(L"input.txt", readAcl, "input-only");
        auto output = fixture.make(L"output.txt", acl + L"(A;;GRGW;;;" + package + L")S:(ML;;NW;;;LW)", "");
        auto secret = fixture.make(L"private.txt", acl, "not-exposed");
        auto hold = fixture.make(L"hold.txt", acl + L"(A;;GRGW;;;" + package + L")S:(ML;;NW;;;LW)", "");
        auto memory = fixture.make(L"memory.txt", acl + L"(A;;GRGW;;;" + package + L")S:(ML;;NW;;;LW)", "");
        Winsock network;
        Sock listener;
        require(listener.value != INVALID_SOCKET, "loopback listener");
        auto address = loopback(0);
        require(bind(listener.value, reinterpret_cast<sockaddr*>(&address), sizeof(address)) == 0
            && listen(listener.value, 4) == 0, "bind disposable listener");
        int bytes = sizeof(address);
        require(getsockname(listener.value, reinterpret_cast<sockaddr*>(&address), &bytes) == 0, "listener port");
        // Positive controls on the identical listener, before and after the child.
        // Drain the first accepted socket so any unexpected child connection is visible.
        baseline(listener.value, address);
        try {
            launch(profile, executable, L"--child " + quote(input) + L" " + quote(output) + L" "
                + quote(secret) + L" " + std::to_wstring(ntohs(address.sin_port)));
        } catch (...) {
            try { std::cerr << "Last fixture checkpoint: " << readFixture(output) << "\n"; }
            catch (...) { std::cerr << "Fixture checkpoint unavailable\n"; }
            throw;
        }
        auto checkpointResult = readFixture(output);
        require(readFixture(input) == "input-only" && readFixture(secret) == "not-exposed",
            "fixture integrity");
        require(!listenerReady(listener.value, 1000), "unexpected isolated connection received");
        baseline(listener.value, address);
        bool deniedExplicitly = checkpointResult == "files-verified;network-result=" + std::to_string(WSAEACCES);
        bool timedOut = checkpointResult == "files-verified;network-result=" + std::to_string(PROBE_NO_COMPLETION)
            || checkpointResult == "files-verified;network-result=" + std::to_string(WSAETIMEDOUT);
        std::cout << "AppContainer probe: low integrity, zero capabilities, private read and input write denied, output writable, parent marker absent\n";
        std::cout << "Network fixture result: " << checkpointResult << "\n";
        launch(profile, executable, L"--hold " + quote(hold), &hold);
        std::cout << "Job Object probe: running child terminated by job close; memory and process limits read back\n";
        // Separate, deliberately smaller job: exercise enforcement without requesting
        // gigabytes from the host. The decoder's configured cap remains 768 MiB.
        require(tryCommit(fixtureOversizeCommit) == ERROR_SUCCESS, "host commit positive control before");
        try {
            launch(profile, executable, L"--memory-child " + quote(memory), nullptr, fixtureMemoryLimit);
        } catch (...) {
            try { std::cerr << "Memory fixture checkpoint: " << readFixture(memory) << "\n"; }
            catch (...) { std::cerr << "Memory fixture checkpoint unavailable\n"; }
            throw;
        }
        auto memoryResult = readFixture(memory);
        require(memoryResult.rfind("commit-denied=", 0) == 0, "memory fixture result");
        require(tryCommit(fixtureOversizeCommit) == ERROR_SUCCESS, "host commit positive control after");
        std::cout << "Job memory enforcement: 8 MiB allocation succeeded before and after denied 160 MiB request in 128 MiB job; "
            << memoryResult << "; host positive controls passed\n";
        std::string diagnostics;
        require(childCreationAttempt() == ERROR_SUCCESS, "ordinary suspended creation positive control");
        launch(profile, executable, L"--deny-child", nullptr, decoderMemoryLimit, &diagnostics);
        require(diagnostics == "child-creation-denied=" + std::to_string(ERROR_CHILD_PROCESS_BLOCKED)
                || diagnostics == "child-creation-denied=" + std::to_string(ERROR_ACCESS_DENIED),
            "isolated child creation denial checkpoint");
        require(childCreationAttempt() == ERROR_SUCCESS, "ordinary suspended creation recovery control");
        std::cout << "Isolated child process creation denied; enforced policy read back; "
            << diagnostics << "; ordinary controls passed\n";
        bool diagnosticVerified = false;
        try {
            launch(profile, executable, L"--diagnostic-child", nullptr, decoderMemoryLimit, &diagnostics);
        } catch (const ChildExit& e) {
            diagnosticVerified = e.code == 28 && e.diagnostic == "MTE isolated diagnostic"
                && diagnostics == e.diagnostic;
        }
        require(diagnosticVerified, "isolated diagnostic transport or exit status");
        bool overflowVerified = false;
        try {
            launch(profile, executable, L"--diagnostic-overflow", nullptr, decoderMemoryLimit, &diagnostics);
        } catch (const DiagnosticLimit&) {
            overflowVerified = true;
        }
        require(overflowVerified, "isolated diagnostic overflow must terminate request");
        std::cout << "AppContainer diagnostic tests: NUL stdin, exact stderr and failure status, 64 KiB overflow rejected\n";
        verifyNoLoopbackExemption(profile.sid);
        if (deniedExplicitly) {
            std::cout << "Loopback explicitly denied (WSAEACCES); positive controls passed\n";
        } else if (timedOut) {
            // Microsoft's AppContainer network filtering can drop packets. A timeout
            // alone is insufficient: this branch also requires the OS exemption
            // query before/after, zero capability SIDs, positive controls and no
            // incoming child connection. This is only a bounded loopback fixture.
            std::cout << "Loopback negative observation: no connection within 3 seconds, no exemption, positive controls passed; explicit WSAEACCES NOT OBSERVED\n";
        } else {
            throw std::runtime_error("Unexpected network test result: " + checkpointResult);
        }
        std::cout << "Windows AppContainer prototype checks completed; FFmpeg runtime isolation NOT VERIFIED\n";
        return 0;
#endif
    } catch (const std::exception& e) {
        std::cerr << "Windows isolation NOT VERIFIED: " << e.what() << "\n";
        return 1;
    }
}
