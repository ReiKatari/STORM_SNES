#include "storm_internal.hpp"
#include <cctype>
#include <string>
#include <vector>

namespace storm {

namespace {

std::string trim_upper(const std::string& s) {
    size_t a = 0;
    while (a < s.size() && std::isspace(static_cast<unsigned char>(s[a]))) ++a;
    size_t b = s.size();
    while (b > a && std::isspace(static_cast<unsigned char>(s[b - 1]))) --b;
    std::string out;
    out.reserve(b - a);
    for (size_t i = a; i < b; ++i) {
        out.push_back(static_cast<char>(std::toupper(static_cast<unsigned char>(s[i]))));
    }
    return out;
}

bool is_hex_str(const std::string& s) {
    if (s.empty()) return false;
    for (char c : s) {
        if (!std::isxdigit(static_cast<unsigned char>(c))) return false;
    }
    return true;
}

} // namespace

std::vector<NormalizedCheatLine> parse_and_normalize_cheat_lines(const char* raw_code, bool* out_all_valid) {
    std::vector<NormalizedCheatLine> out;
    if (out_all_valid) *out_all_valid = true;
    if (!raw_code) {
        if (out_all_valid) *out_all_valid = false;
        return out;
    }

    std::string cur;
    auto flush = [&]() {
        std::string line = trim_upper(cur);
        cur.clear();
        if (line.empty()) return;

        std::string compact;
        compact.reserve(line.size());
        for (char c : line) {
            if (!std::isspace(static_cast<unsigned char>(c))) compact.push_back(c);
        }

        NormalizedCheatLine item;

        // Raw format: AAAAAA:VV or AAAAAA=VV -> Pro Action Replay AAAAAAVV
        auto sep = compact.find(':');
        if (sep == std::string::npos) sep = compact.find('=');
        if (sep != std::string::npos) {
            std::string lhs = compact.substr(0, sep);
            std::string rhs = compact.substr(sep + 1);
            if (is_hex_str(lhs) && is_hex_str(rhs) && lhs.size() <= 6 && rhs.size() <= 2) {
                while (lhs.size() < 6) lhs = "0" + lhs;
                while (rhs.size() < 2) rhs = "0" + rhs;
                item.format = 4;
                item.code = lhs + rhs;
                out.push_back(std::move(item));
                return;
            }
        }

        // SNES Game Genie: XXXX-XXXX
        if (compact.size() == 9 && compact[4] == '-') {
            std::string lhs = compact.substr(0, 4);
            std::string rhs = compact.substr(5, 4);
            if (is_hex_str(lhs) && is_hex_str(rhs)) {
                item.format = 3;
                item.code = compact;
                out.push_back(std::move(item));
                return;
            }
        }

        // SNES Pro Action Replay: 8 hex digits (AAAAAAVV)
        std::string no_dash;
        for (char c : compact) if (c != '-') no_dash.push_back(c);
        if (no_dash.size() == 8 && is_hex_str(no_dash)) {
            item.format = 1;
            item.code = no_dash;
            out.push_back(std::move(item));
            return;
        }

        // Reject invalid/unrecognized cheat syntax cleanly (SNES-059)
        if (out_all_valid) *out_all_valid = false;
    };

    for (const char* p = raw_code; *p; ++p) {
        char c = *p;
        if (c == '\n' || c == '\r' || c == '+' || c == ';' || c == ',') {
            flush();
        } else {
            cur.push_back(c);
        }
    }
    flush();

    return out;
}

} // namespace storm
