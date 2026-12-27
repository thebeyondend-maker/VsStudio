import contextlib, io, os, runpy, sys, time, traceback

LIMIT = 10  # seconds, stops endless loops

def run(path, stdin):
    out, folder = io.StringIO(), os.path.dirname(path)
    end = time.monotonic() + LIMIT
    def watch(frame, event, arg):
        if time.monotonic() > end:
            raise TimeoutError(f"Stopped after {LIMIT} s")
        return watch
    old_in, old_dir, old_mods = sys.stdin, os.getcwd(), set(sys.modules)
    sys.stdin = io.StringIO(stdin)
    sys.path.insert(0, folder)
    try:
        os.chdir(folder)
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(out):
            try:
                sys.settrace(watch)
                runpy.run_path(path, run_name="__main__")
            except SystemExit:
                pass
            except BaseException:
                sys.settrace(None)
                traceback.print_exc()
            finally:
                sys.settrace(None)
    finally:
        sys.stdin = old_in
        sys.path.remove(folder)
        os.chdir(old_dir)
        for name in set(sys.modules) - old_mods:  # reload edited modules next time
            if str(getattr(sys.modules[name], "__file__", "")).startswith(folder):
                del sys.modules[name]
    return out.getvalue()[-20000:]

def extend(script, text):
    """Extension API: a .py file with run(text) -> new text."""
    return str(runpy.run_path(script)["run"](text))
