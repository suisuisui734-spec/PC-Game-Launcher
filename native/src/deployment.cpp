#include "pcgame/deployment.hpp"
#include <algorithm>

namespace pcgame {
bool safe_relative_path(const std::string& p) {
    if (p.empty() || p.front() == '/' || p.find('\\') != std::string::npos ||
        p.find(':') != std::string::npos) return false;
    std::size_t start = 0;
    while (start <= p.size()) {
        const auto end = p.find('/', start);
        const auto part = p.substr(start, end == std::string::npos ? end : end - start);
        if (part.empty() || part == "." || part == "..") return false;
        if (end == std::string::npos) break;
        start = end + 1;
    }
    return true;
}

bool validate_manifest(const PayloadManifest& m, const std::string& abi) {
    return !m.component.empty() && !m.version.empty() && m.abi == abi &&
        safe_relative_path(m.entrypoint) && m.sha256.size() == 64 &&
        std::all_of(m.sha256.begin(), m.sha256.end(), [](unsigned char c) {
            return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') ||
                   (c >= 'A' && c <= 'F');
        });
}
}
