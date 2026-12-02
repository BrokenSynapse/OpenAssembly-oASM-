"""Run an independent native task from a checkpoint of the current interpreter."""
from _ioc import task_op, epoch_barrier


def start(function, *args, foreground=False, lane=None):
    if lane is not None and lane < 0:
        raise ValueError('Expected a nonnegative logical CPU index')
    task = task_op(44, int(foreground), 0 if lane is None else lane + 1)
    if task < 0:
        raise RuntimeError("Task unavailable")
    if task == 0:
        try:
            result = int(function(*args) or 0)
        except BaseException:
            import traceback
            traceback.print_exc()
            result = 1
        task_op(45, result & 0xffffffff)
    return task


def join(task):
    while True:
        state = task_op(46, task)
        if state < 0:
            raise ValueError("Unknown or collected task")
        if state:
            return task_op(47, task)
        epoch_barrier()
