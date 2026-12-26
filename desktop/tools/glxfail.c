/*
 * LD_PRELOAD shim that makes every GLX context request fail, as a broken
 * GPU driver does, to check that Skiko falls back to software rendering.
 *
 *   cc -shared -fPIC -O2 -o glxfail.so glxfail.c
 */
#include <stddef.h>

void *glXChooseVisual(void *dpy, int screen, int *attribs)
{
	(void)dpy; (void)screen; (void)attribs;
	return NULL;
}

void *glXChooseFBConfig(void *dpy, int screen, const int *attribs, int *n)
{
	(void)dpy; (void)screen; (void)attribs;
	if (n)
		*n = 0;
	return NULL;
}

void *glXCreateContext(void *dpy, void *visual, void *share, int direct)
{
	(void)dpy; (void)visual; (void)share; (void)direct;
	return NULL;
}
