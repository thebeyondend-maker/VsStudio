#pragma once
#include <stddef.h>
#ifdef __cplusplus
extern "C" {
#endif
/* Returns the line of the first bracket error, or 0 if the code is fine */
int check_brackets(const char* s, size_t n, int hash_comments, char* msg, size_t cap);
#ifdef __cplusplus
}
#endif
