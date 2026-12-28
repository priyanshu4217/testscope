# Benchmarks

Measured on [Apache Commons Lang](https://github.com/apache/commons-lang) in December 2026: 341 test classes with
112,000 tests. The computer was a laptop with a Ryzen 7 5800H, 16 GB of memory, Windows 11 and Java 21.

## Does it miss failures?

**No failure was missed in 25 real bugs.**

We took fixes from the project's history and undid them one at a time on a recorded commit, which brings the original
bug back while keeping the tests that catch it. Then we ran the full suite and checked whether TestScope had selected
every test class that failed.

| | |
|---|---|
| Fixes undone | 29, at most two per class |
| Bugs that made a test fail | 25 (two broke no test, two didn't compile) |
| Failing test classes | 36 |
| **Failing test classes that TestScope would have skipped** | **0** |
| Test classes selected per bug | median 11, from 1 to 321 |

Two full runs without any change had no failures, so flaky tests didn't affect the result. Only the rule "a class it
used has changed" counted here. Reasons to run everything were ignored, because they would hide a miss.

This is good evidence for one project, not proof for every project. See the
[known gaps](../README.md#known-gaps), and use shadow mode to check your own.

## How much does it skip?

For each of the 90 commits up to 22 December 2026, we worked out what TestScope would select if the recording had been
made on the commit before it. The dependencies come from one real recording, so these numbers are close estimates.

| Commits | Test classes selected |
|---|---|
| 72 of 90 | median 2 of 341, at most 67 |
| 18 of 90 | 321 or more |

The 18 large ones are correct. A base class shared by almost every test checks `ToStringStyle` after each test, so
a change to it, or to a class it uses, really can break them all.

## How much time does it save?

Four real commits, each run twice from the same starting point: once in full (shadow mode) and once with `testscope run`. Times cover
the whole Maven run, including compiling and choosing the tests.

| Commit | Test classes selected | Full run | TestScope | Difference |
|---|---|---|---|---|
| 04f07c2, edits one test | 1 | 5 min 16 s | 1 min 3 s | 80% less |
| d7f4241, fixes `CompareToBuilder` | 9 | 5 min 34 s | 1 min 10 s | 79% less |
| dd77599, changes a shared reflection helper | 71 | 4 min 58 s | 1 min 34 s | 69% less |
| ee356d5, changes a class that nearly every test uses | 324 | 4 min 54 s | 5 min 9 s | 5% more |

Compiling and the project's other build checks take about a minute, so a run can't get much shorter than that. When
nearly everything is selected, TestScope's own work makes the run slightly slower.

We picked these commits to cover small, medium and large selections, so don't average them. The recording was made once,
on a commit from the same week, and adjusted to match each commit's parent.

## What does recording cost?

One recording took 14 minutes with eight JVMs at once.

A normal run takes about 5 minutes on one JVM. Recording is slower because every test class gets a new JVM, so do it
at night or on the main branch, not on every pull request.
