#!/usr/bin/env python3
"""Generates docs/api.md, the API reference, from the doc comments in src/*.blood.

Run from the repository root: python3 -I docs/gen_api.py

Every `pub` item is listed with its full doc comment: functions with their signature, structs
with their fields (and defaults), enums with their variants, and constants. Test files and
private items are left out.
"""
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "src"
OUT = ROOT / "docs" / "api.md"

# Reading order: from modelling a problem to solving it and looking inside.
FILES = [
    ("model", "Model and solution: entity and fact classes, variables, pinning, shadow variables"),
    ("domain", "`@derive(plasma.Domain)`: declare the model on a struct's fields"),
    ("score", "Scores and score kinds"),
    ("stream", "Constraint Streams: the incremental constraint network"),
    ("explain", "Score explanation and constraint verification"),
    ("solver", "Solving: configuration, phases, construction heuristics, results"),
    ("termination", "Termination conditions"),
    ("acceptor", "Local search acceptors"),
    ("selector", "Move selectors"),
    ("neighbourhood", "Selection order and neighbourhood walks"),
    ("director", "Score director and moves"),
    ("list", "List variables and list moves"),
    ("change", "Problem changes during solving"),
    ("manager", "Solver manager: many jobs in parallel"),
    ("benchmark", "Benchmarking configurations"),
    ("jrandom", "The random number generator"),
    ("kopt", "k-opt moves"),
]

PUB = re.compile(r"^pub (fn|struct|enum|const|trait) ")


def blocks(lines, i):
    """The body of a struct or enum starting at line i: lines up to the closing brace."""
    out = []
    depth = 0
    for j in range(i, len(lines)):
        line = lines[j]
        depth += line.count("{") - line.count("}")
        out.append(line)
        if depth <= 0 and j > i or (j == i and depth == 0):
            return out, j
    return out, len(lines) - 1


def members(body):
    """Fields or variants of a struct or enum body, each with its doc comment."""
    items = []
    doc = []
    for line in body[1:-1]:
        s = line.strip()
        if s.startswith("///"):
            doc.append(s[3:].strip())
        elif s.startswith("//") or not s:
            doc = []
        else:
            items.append((s.rstrip(","), " ".join(doc)))
            doc = []
    return items


def signature(lines, i):
    """A function signature, possibly over several lines, without its body."""
    sig = []
    for j in range(i, len(lines)):
        sig.append(lines[j].strip())
        if lines[j].rstrip().endswith(("{", "}")):
            break
    text = " ".join(sig)
    depth = 0
    k = 0
    while k < len(text):
        ch = text[k]
        if ch in "([":
            depth += 1
        elif ch in ")]":
            depth -= 1
        elif ch == "{" and depth == 0:
            # `needs { .. }`, `from { .. }` and `fails { .. }` are part of the signature.
            if re.search(r"\b(needs|from|fails)\s*$", text[:k]):
                k = text.index("}", k) + 1
                continue
            return text[:k].rstrip()
        k += 1
    return text


def items_of(path):
    lines = path.read_text().split("\n")
    out = []
    doc = []
    i = 0
    while i < len(lines):
        line = lines[i]
        s = line.strip()
        if s.startswith("///"):
            doc.append(s[3:].strip())
        elif s.startswith("@"):
            pass
        elif PUB.match(line):
            kind = PUB.match(line).group(1)
            if kind in ("struct", "enum") and line.rstrip().endswith("{"):
                body, end = blocks(lines, i)
                head = line.rstrip()[:-1].strip()
                out.append((kind, head, " ".join(doc), members(body)))
                i = end
            elif kind == "fn":
                out.append((kind, signature(lines, i), " ".join(doc), []))
            else:
                out.append((kind, s, " ".join(doc), []))
            doc = []
        elif s and not s.startswith("//"):
            doc = []
        i += 1
    return out


def anchor(title):
    return re.sub(r"[^a-z0-9 -]", "", title.lower()).replace(" ", "-")


def main():
    parts = [
        "# Plasma API reference",
        "",
        "Generated from the doc comments in `src/` by `docs/gen_api.py`; don't edit by hand. "
        "For how the pieces fit together, read the [guide](guide.md) first.",
        "",
        "Every name lives in the `plasma` namespace: `Model.new` is `plasma.Model.new`. "
        "Parameters borrow unless marked `mut` or `move`.",
        "",
    ]
    toc = []
    body = []
    for name, title in FILES:
        path = SRC / f"{name}.blood"
        items = items_of(path)
        if not items:
            continue
        heading = f"{title} (`src/{name}.blood`)"
        toc.append(f"- [{title}](#{anchor(heading)})")
        body += ["", f"## {heading}", ""]
        for kind, head, doc, mems in items:
            body.append(f"### `{head}`" if kind != "fn" else "```blood\n" + head + "\n```")
            if doc:
                body += ["", doc]
            if mems:
                body.append("")
                for m, mdoc in mems:
                    body.append(f"- `{m}`" + (f": {mdoc}" if mdoc else ""))
            body.append("")
    OUT.write_text("\n".join(parts + toc + body).rstrip() + "\n")
    print(f"wrote {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
