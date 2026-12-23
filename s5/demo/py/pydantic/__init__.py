"""Minimal stand-in for pydantic (web demo only).

Supports what the backend's request models use: defaults, Literal[...] choices and
Annotated[..., BeforeValidator(fn)]. Invalid input raises ValueError (HTTP 422 on the real server).
"""
import typing


class BeforeValidator:
    def __init__(self, fn):
        self.fn = fn


def _check(name, hint, value):
    origin = typing.get_origin(hint)
    if origin is typing.Annotated:
        base, *meta = typing.get_args(hint)
        for m in meta:
            if isinstance(m, BeforeValidator):
                value = m.fn(value)
        return _check(name, base, value)
    if origin is typing.Literal:
        if value not in typing.get_args(hint):
            raise ValueError(f"{name}: {value!r} is not one of {typing.get_args(hint)}")
        return value
    if hint is int and not (isinstance(value, int) and not isinstance(value, bool)):
        raise ValueError(f"{name}: expected an integer")
    return value


class BaseModel:
    def __init__(self, **data):
        hints = typing.get_type_hints(type(self), include_extras=True)
        for name, hint in hints.items():
            if name in data:
                value = data[name]
            elif hasattr(type(self), name):
                value = getattr(type(self), name)
            else:
                raise ValueError(f"{name}: field required")
            if value is not None:
                value = _check(name, hint, value)
            setattr(self, name, value)