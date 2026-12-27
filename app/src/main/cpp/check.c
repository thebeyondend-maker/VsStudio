#include "check.h"
#include <stdio.h>

int check_brackets(const char* s, size_t n, int hash, char* msg, size_t cap) {
    char open[512];
    int lines[512], top = 0, line = 1;
    for (size_t i = 0; i < n; i++) {
        char c = s[i], next = i + 1 < n ? s[i + 1] : 0;
        if (c == '\n') line++;
        else if ((hash && c == '#') || (!hash && c == '/' && next == '/')) {
            while (i + 1 < n && s[i + 1] != '\n') i++;
        } else if (!hash && c == '/' && next == '*') {
            for (i += 2; i < n && !(s[i] == '*' && i + 1 < n && s[i + 1] == '/'); i++)
                if (s[i] == '\n') line++;
            i++;
        } else if (c == '"' || c == '\'' || c == '`') {
            while (i + 1 < n && s[i + 1] != '\n' && s[++i] != c)
                if (s[i] == '\\') i++;
        } else if (c == '(' || c == '[' || c == '{') {
            if (top == 512) return 0;
            open[top] = c;
            lines[top++] = line;
        } else if (c == ')' || c == ']' || c == '}') {
            char want = c == ')' ? '(' : c == ']' ? '[' : '{';
            if (!top || open[--top] != want) {
                snprintf(msg, cap, "Line %d: unexpected '%c'", line, c);
                return line;
            }
        }
    }
    if (!top) return 0;
    snprintf(msg, cap, "Line %d: unclosed '%c'", lines[top - 1], open[top - 1]);
    return lines[top - 1];
}
