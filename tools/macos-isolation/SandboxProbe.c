// SPDX-License-Identifier: Apache-2.0
// Development-only synthetic probe, never used for decoding or shipped.
#include <arpa/inet.h>
#include <errno.h>
#include <fcntl.h>
#include <poll.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>

static int access_result(const char *path, int flags) {
    // Open only the disposable fixture, never truncate or write it.
    int fd = open(path, flags | O_NOFOLLOW);
    if (fd < 0) return errno;
    close(fd);
    return 0;
}
static int network_result(unsigned short port) {
    int fd = socket(AF_INET, SOCK_STREAM, 0);
    if (fd < 0) return errno;
    int err = 0;
    struct sockaddr_in addr = {0};
    addr.sin_len = sizeof(addr);
    addr.sin_family = AF_INET;
    addr.sin_port = htons(port);
    addr.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
    if (fcntl(fd, F_SETFL, O_NONBLOCK) < 0) err = errno;
    else if (connect(fd, (struct sockaddr *)&addr, sizeof(addr)) < 0) {
        err = errno;
        if (err == EINPROGRESS) {
            struct pollfd p = {fd, POLLOUT, 0};
            int ready = poll(&p, 1, 2000);
            if (ready == 0) err = ETIMEDOUT;
            else if (ready < 0) err = errno;
            else {
                socklen_t len = sizeof(err);
                if (getsockopt(fd, SOL_SOCKET, SO_ERROR, &err, &len) < 0) err = errno;
            }
        }
    }
    close(fd);
    return err;
}
static int denied(int err) { return err == EACCES || err == EPERM; }

int main(int argc, char **argv) {
    if (argc != 4 || (strcmp(argv[1], "control") && strcmp(argv[1], "sandbox"))) return 2;
    char *end = NULL;
    long port = strtol(argv[3], &end, 10);
    if (!end || *end || port < 1 || port > 65535) return 2;
    int reading = access_result(argv[2], O_RDONLY);
    int writing = access_result(argv[2], O_WRONLY);
    int network = network_result((unsigned short)port);
    // Inherited stdout is our test-only IPC channel, not an unrestricted path.
    printf("read=%d write=%d connect=%d\n", reading, writing, network);
    fflush(stdout);
    if (!strcmp(argv[1], "control")) return reading || writing || network ? 3 : 0;
    return denied(reading) && denied(writing) && denied(network) ? 0 : 4;
}
