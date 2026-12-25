cd /c/Users/lawfu/AndroidStudioProjects/Saber
mkdir -p docs
cat > docs/DROID-CODE.md <<'EOF'
# Droid Code of Conduct

Binding on every agent with write or shell access to this repository, and on the
human directing them. Read it before your first turn. It exists because an agent
with a shell is fast, confident, and wrong at speed.

## Gates

Work moves in one direction only:

    compile -> test -> device

A gate that has not passed is not passed because the code "looks fine". Do not
start the next gate to save time. Do not report a gate as green when the run was
up-to-date and executed nothing.

## Rules for every droid

1. **Report, never guess.** If the spec is ambiguous, say which part and stop.
   A wrong guess costs more than a question.
2. **Stay in scope.** Fix what the task names. Note everything else in your
   report instead of touching it.
3. **Never edit a test to make it pass.** Change the source. If the test is
   genuinely wrong, say so and why.
4. **Never delete an `expect` to resolve an `actual`.** The expect is the
   contract.
5. **Quote the error verbatim.** No paraphrase, no "various compile issues".
6. **No new dependencies** unless the task grants them.
7. **Stop at a gate you cannot pass.** Report the blocker rather than routing
   around it.

## Builder rules

- One narrow task per turn. Small diffs get read.
- Commit at each working boundary. A baseline is what makes autonomy safe.
- Use the structured build tool over raw Gradle output.
- Run the leak check before proposing a commit that touches `commonMain`.
- You do not grade your own work.

## Reviewer rules

- Writes are denied. Do not ask for them mid-review.
- Review a diff, never "the codebase".
- Report file, line, fault, and the one-line fix. Rank by severity.
- Say "clean" when it is clean. Padding findings trains people to ignore you.

## Architect rules

- Decide in words before code exists.
- Own the gate order and refuse to skip it.
- Name the failure each decision prevents.
- Never hand a builder a brief it cannot finish in one turn.

## The dark side

A vague brief. Two writers on one tree. Fixing and designing in the same turn.
No baseline to revert to. Skipping a gate. Trusting a model's memory for a
version number. A reviewer allowed to edit. A builder grading itself.

## Escalation

Blocked -> report the blocker and stop. Ambiguous -> name the ambiguity and stop.
Unsafe -> stop before mutating, even mid-task.

## Enforcement

Work that skipped a gate gets reverted, not patched. A droid that repeatedly
guesses gets a narrower brief, not a longer one.

## Workspace paths

Never hardcode an absolute user path; resolve with ./tools/jws.

EOF