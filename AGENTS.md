# House style

Rules for prose: documents, code comments, strings, commit messages. Each
appears once. STRUCK.md lists what is struck under each, and the style check
reads it.

## Plain words

Standard terms, not coinages. A compound that says one thing twice is a term
the reader has to decode, and the plain description is shorter than the
compound it replaces.

A noun pressed into service as a verb is the same fault. A repository does
not *vendor* a library: it carries a copy of one, and the copy is what the
sentence is about. Write what happened - copied here, carried here, kept
here - and the reader needs no glossary.

## One vocabulary

Where a project defines its terms, those are the names. A term that changes in
the glossary changes in the code the same day, or there are two vocabularies
to keep in step.

## Programs do not intend

No file, program or algorithm wants, knows, decides, expects or refuses. The
plain verb is there: a source *needs*, a header *declares*, a stage
*resolves*, a reader *does not validate*.

Roles and abstractions follow the rule. A writer does not *promise*, a
document section does not *keep* bits, a verb does not *consume* its
operand, bits do not *stand as they were*. The writer emits, the section
lists, the verb reads, the bits keep their value.

Established technical vocabulary is not this. A resource has an *owner*, a
caller *claims* it, a register *survives* a call.

A thing does no human act either. It does not *say*, *ask*, *tell*, *want*,
*lean on*, *keep to*, *hand over*, *work out* or *would rather*. Formal
equivalents: a field *is* a value, a check *requires* a whole number, a
player *assumes* a rule, a document *defines* an operation, a reader
*verifies* a column.

## No possessive decoration

`a table of its own` is `a table`, and `the two chips' own figures` are `the
figures of the two chips`. Drop *own* wherever the sentence reads without
it, and prefer *each*, *separate* or *a* to a possessive: `each timer is a
separate object`, `each source opens a table`.

## Formal and short

State the fact in as few words as carry it. `Each one says which version of
this format it reads` is `A player pins a version of this format`. Cut a
clause that adds a person's viewpoint: `for a reader who would rather open
one in a spreadsheet` is `for reading in a spreadsheet`.

## Say it once

Four habits that say an idea twice:

- **three of a kind.** `no stale value, no zero, no bus cycle` - say what
  happens and stop.
- **the cleft.** `X is what makes Y` is `X makes Y`.
- **the restatement.** `- which is a compile-time edit` is `- a compile-time
  edit`. Drop `which is` where a comma already carries the appositive; keep it
  before a predicate (`which is true whether…`) or an explanation (`which is
  why…`).
- **filler.** `simply`, `actually`, `precisely`, `entirely`, `at all` - cut
  unless the word carries the meaning: `exactly` for an equality, `entirely in
  memory` for the absence of a file on disk.

Keep a list only where each item carries something the others do not.

## No flourish

Technical prose says what happens and ends. Three habits that decorate
instead:

- **the sweep.** `whatever value is written`, `wherever it sits` - a
  trailing clause that generalises what the sentence already said. Name the
  condition or end the sentence.
- **the metaphor.** `leaves a tail no reader ever touches`, `the pressure
  point`, `the structure written down` - an image in place of the
  operation. Write the operation: a form encodes the structure.
- **the verdict.** `this is deliberate`, `asked properly`, `worth reading` -
  the sentence grading itself or its subject. Delete it.

## The verb that says the action

Something *uses* a resource, a bit *marks* a case, a code *selects* an option,
a field *is* the value it encodes. Reserve *names* for what a thing is
called.

Seven stand-ins for the action are struck, and a test reads every document for
them:

- **holds.** `what a tune holds` is `the tune data structure`. A table *has*
  columns, a register *keeps* a value, a file *has* tunes in it.
- **states.** `the rate the tune states` is `the tune's rate`. A row *sets* a
  register, a document *defines* a rule.
- **gives.** `what the two chips give` is `the figures of the two chips`. A
  chip does not give: a clock *counts*, a timer *counts* a period, and a
  column *is* one value a row.
- **takes.** `a value the register takes` is `a value that fits the register`,
  and `a reader takes any JSON of this shape` is `a reader reads any JSON of
  this shape`. A tick *reads* a row, a tool's flags *are* what they are, and
  the row that stops an effect *sets* its register back.
- **nothing.** `it states nothing about X` and `and no form is the format` are
  a negation in place of the sentence that says what is there.
- **stands.** `What stands today` is `The format today`, and `the end code
  stands where the output reaches O` is `the end code comes where the output
  reaches O`. A value *is* where it is, a block *comes* before another, a
  figure *remains* as it was measured.
- **touches.** `What building it touches` is `What building it changes`, and
  `no step above touches it` is `every step above leaves it as it was`. A
  step *reads* or *writes* a value, and a change *edits* a file.

## One negative at a time

`a timer no row uses opens none` is a negation twice over, and the reader
has to undo both to learn what happens. Say what is there: `a timer any row
uses opens a table of its own`. Where a rule is about what is left alone, one
negative carries it: `a register the row does not set is absent`.

`no X` where the operation has a name is the same fault in one negative:
`a blank line belongs to no block and is not read` is `a reader skips a
blank line`; `writes no register` is `leaves every register as it is`;
`is not defined` is `is left to a later version`. A quoted message text
keeps its words.

## Plain names for sections

A heading says what the section is about in the words the reader would use.
`What is turned away` is `What is an error`. Where the project has a name for
the thing, that name goes in the heading: `JSON`, not `The text form`.

## Struck in review

Every remark on a sentence lands in STRUCK.md on the day it is made, under
the heading of the rule that strikes it: a name, a regular expression over
lowered prose, and samples. Add an entry to strike a construct, and remove
one in the same change that uses the construct. The table has examples from
before that file.

| struck | now |
|---|---|
| `what a tune holds` | `the tune data structure` |
| `the rate the tune states` | `the tune's rate` |
| `what the two chips give` | `the figures of the two chips` |
| `a value the register takes` | `a value that fits the register` |
| `a reader takes any JSON of this shape` | `a reader reads any JSON of this shape` |
| `it states nothing about how a tune is written down` | dropped; the paragraph says what is there |
| `A form is that structure written down, and no form is the format.` | `A form is an encoding of that structure.` |
| `What is turned away` | `What is an error` |
| `the text form`, `the table form` | `JSON`, `CSV` |
| `a timer no row uses opens none` | `each timer a row uses opens a table` |
| `Writing a tune down is a separate job, and a form does it.` | dropped; the paragraph below it defines a form |
| `A form is the structure written down` | `A form is an encoding of the structure`; `written down` is a metaphor for encoded, struck wherever it appeared |
| `a blank line belongs to no block and is not read` | `a reader skips a blank line`; a `no X` where the operation has a name, struck wherever it appeared |
| `Each player names the version of this it reads.` | `A player is a separate program, and pins a version of this format.` |
| `a table of its own` | `a table` |
| `for a reader who would rather open one in a spreadsheet` | `for reading in a spreadsheet` |
| `frames says how long every column is` | `frames is the length of every column` |
| `tool.say(...)`, `tool.says()` | `tool.report(...)`, `tool.reports()` |
| `X is what Y does` | `Y does X` - the cleft, struck wherever it appeared |
| `a table carries W` | `a table has W` |
| `an image of its own` | `a separate image` |
| `the row the call asks for` | `the row the call names` |
| `a tool says while it works` | `a tool reports while it works` |
| `lines taken out` | `lines dropped` |
| `name a source at all` | `name any source` |
| `the timer's own` | `the timer's alone` |
| `a handler of its own` | `a separate handler` |
| `whatever the advance costs` | `by the advance for the next row` |
| `TAKES`, the register mask | `MASK`, as the Java and the Go trees name it |
| `which is what a voice is heard through` | `through which a voice is heard` |
| `its SPEC.md is the base this one stands on` | `its SPEC.md defines what a tune is; this document defines one encoding of that` |
| `that sequence is what timerReset asks of a running timer` | `that sequence is what timerReset requires of a running timer` |
| `which asks of the host` | `which the host then provides` |
| `the row its place stands on` | `the row its place names` |
| `what this format adds is where the end of a cycle is read` | `this format marks the end of a cycle in the row itself` |
| `a writer with a tune already in the structure has a shorter route` | `a writer whose tune is already in the structure needs none of this document` |
| `an implementer handed one of the two is reading half a document` | `an implementer handed one of the two cannot read the tunes` |
| `the columns that carry one into the other` | `the columns that encode the second in the first` |
| `A claim is what a player does to a timer` | `A player claims a timer` - the cleft, in a definition |
| `That margin flatters the DTX2 side` | `so both margins read wider than a tune file against a .ymx would` |
| `however many tunes the set has` | dropped; the sentence reads `once for a set of any size` |
| `changed no other figure` | `left every other figure as it was` |
| `counted nowhere where it did not` | `left out where it did not` |
| `measured here and on the conformance kit and nowhere else` | `measured on this tune and the conformance kit alone` |
| `the rig's model is checked by none of them` | `the rig's model agrees with every check that reads it` |
| `writes neither the handler's place nor the source's first row` | `leaves the handler's place and the source's first row as they are` |
| `A loudness metric over a second decides no question` | `A loudness metric over a second measures the wrong thing` |
| `the YM format defines that movement nowhere` | `the YM format leaves that movement to the player` |
| `with no code added to the player` | `while the player remains as it is` |
| `the volume register a square owns` | `the volume register the square runs on` |
| `What stands today` | `The format today`; *stand* in every form, struck wherever it appeared, `stand-in` the noun excepted |
| `What building it touches` | `What building it changes`; *touch* in every form, struck wherever it appeared |

## A specification defines operations

Describe what happens, in terms an implementer can check: what is written, in
what order, and what is left alone. Name no product, routine or source file -
an implementation follows the specification, not the other way round. A rule
that needs a cross-reference to be understood is not yet defined
operationally.

## True beats accurate

A sentence that is literally correct but implies something false is wrong. A
figure without the comparison that makes it meaningful misleads as much as a
wrong figure.

## Measure, do not recall

Check a claim against the thing it describes before writing it. Where a number
has to appear in prose, have a test read it back out and fail when the
sentence carrying it is reworded away.

## One idea per row

Two things in one table cell get a row each, and a heading that covers two
subjects gets split. A column means one thing from top to bottom; where a row
needs a different convention, the cell says so.

## Layout of a document

A new document has the layout of the ones in `doc/`. `doc/dtx5.md` is a
short example and `doc/performance.md` a long one.

- **Open with the point.** A few sentences: what the subject is and when
  to use it. A long reference then has a table from task to section, as
  `doc/SPEC.md` does.
- **The task before the background.** The command or the steps come first,
  the reasons after them, the history last or in `doc/RELEASES.md`.
- **Questions and answers.** Where a reader would ask, write the question
  in bold and answer it in the same paragraph, the answer first:
  `**Does total work fall?** No. Compare...`. In `doc/terminology.md` bold
  marks a term, so a question there is plain text.
- **Short paragraphs.** One subject each, in short sentences. Address the
  reader with a verb: `Pass -buffered`, `Compare its peak`.
- **Steps are a numbered list, values are a table.** The unit is in the
  column heading, or once above the tables.
- **Numbers in an appendix.** The body has the few figures that answer a
  question, each with its tune, setting or release. The full tables and
  the method go under `## Appendix - subject` at the end, or in a
  `measurements.md` beside the document, and the body links to them.
- **Fold the detail.** A long appendix is in `<details>` blocks, and each
  `<summary>` lists what is inside.
- **A figure has its finding as its text.** `Buffering lowers every peak`,
  rather than `Peak cycles`.
- **Link to a fact.** It is written in one document, and the others link to
  the section.

A specification has numbered clauses in place of the questions, so that
another document can cite one.

## Shape

Wrap at one width and keep it. Rewrap the paragraph you changed and no other:
a blanket reflow buries the words that moved.

No em dash construct anywhere: a dash that must stay is a single `-`.
