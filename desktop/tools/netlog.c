/*
 * LD_PRELOAD shim for the zero-request test: logs every connect, sendto,
 * sendmsg and getaddrinfo of the process to the file named by NETLOG, then
 * calls the libc function. Catches calls through libc only, so the test
 * also runs the app in an empty network namespace.
 *
 *   cc -shared -fPIC -O2 -o netlog.so netlog.c -ldl
 */
#define _GNU_SOURCE
#include <arpa/inet.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <netdb.h>
#include <netinet/in.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>

static void note(const char *call, const struct sockaddr *sa)
{
	const char *path = getenv("NETLOG");
	char line[200], addr[INET6_ADDRSTRLEN] = "";
	int n, fd;

	if (!path)
		return;
	if (!sa) {
		n = snprintf(line, sizeof(line), "%d %s connected-socket\n", getpid(), call);
	} else if (sa->sa_family == AF_INET) {
		const struct sockaddr_in *in = (const void *)sa;
		inet_ntop(AF_INET, &in->sin_addr, addr, sizeof(addr));
		n = snprintf(line, sizeof(line), "%d %s inet %s:%u\n", getpid(), call, addr, ntohs(in->sin_port));
	} else if (sa->sa_family == AF_INET6) {
		const struct sockaddr_in6 *in6 = (const void *)sa;
		inet_ntop(AF_INET6, &in6->sin6_addr, addr, sizeof(addr));
		n = snprintf(line, sizeof(line), "%d %s inet6 [%s]:%u\n", getpid(), call, addr, ntohs(in6->sin6_port));
	} else if (sa->sa_family == AF_UNIX) {
		const struct sockaddr_un *un = (const void *)sa;
		/* Abstract names start with a NUL byte. */
		n = snprintf(line, sizeof(line), "%d %s unix %s%s\n", getpid(), call,
			     un->sun_path[0] ? "" : "@", un->sun_path[0] ? un->sun_path : un->sun_path + 1);
	} else if (sa->sa_family == AF_NETLINK) {
		/* Kernel-local, never leaves the machine. */
		n = snprintf(line, sizeof(line), "%d %s netlink\n", getpid(), call);
	} else {
		n = snprintf(line, sizeof(line), "%d %s family %d\n", getpid(), call, sa->sa_family);
	}
	fd = open(path, O_WRONLY | O_APPEND | O_CREAT | O_CLOEXEC, 0600);
	if (fd < 0)
		return;
	if (write(fd, line, n) != n)
		perror("netlog");
	close(fd);
}

int connect(int fd, const struct sockaddr *sa, socklen_t len)
{
	static int (*real)(int, const struct sockaddr *, socklen_t);
	if (!real)
		real = dlsym(RTLD_NEXT, "connect");
	note("connect", sa);
	return real(fd, sa, len);
}

ssize_t sendto(int fd, const void *buf, size_t n, int flags, const struct sockaddr *sa, socklen_t len)
{
	static ssize_t (*real)(int, const void *, size_t, int, const struct sockaddr *, socklen_t);
	if (!real)
		real = dlsym(RTLD_NEXT, "sendto");
	if (sa)
		note("sendto", sa);
	return real(fd, buf, n, flags, sa, len);
}

ssize_t sendmsg(int fd, const struct msghdr *msg, int flags)
{
	static ssize_t (*real)(int, const struct msghdr *, int);
	if (!real)
		real = dlsym(RTLD_NEXT, "sendmsg");
	if (msg->msg_name)
		note("sendmsg", msg->msg_name);
	return real(fd, msg, flags);
}

int getaddrinfo(const char *node, const char *service, const struct addrinfo *hints, struct addrinfo **res)
{
	static int (*real)(const char *, const char *, const struct addrinfo *, struct addrinfo **);
	const char *path = getenv("NETLOG");
	if (!real)
		real = dlsym(RTLD_NEXT, "getaddrinfo");
	if (path && node) {
		FILE *f = fopen(path, "ae");
		if (f) {
			fprintf(f, "%d getaddrinfo %s\n", getpid(), node);
			fclose(f);
		}
	}
	return real(node, service, hints, res);
}
