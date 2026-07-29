notes:

- ask many questions to avoid ambiguity and assumptions and to help decide best possible
  implementation.
- use caveman always.
- break the plan down for multuple agents to implement sequentially/in-order but individually. These
  are not sub-agents and should be done able to work over periods of time. they will be working off
  this plan in a file. main section of plan for agent tasks should look something like:
    ```
    ### AGENT 1 task: <task title>"
    ... task details ...
    ### AGENT 2 task: <task title>"
    etc. etc.
    ```
  (header formatting can be tweaked)
- don't include the initial task of writing the plan to a file. I will do that.
- add instructions to keep a very strong, explicit TODO list so agent doesn't get lost. say to
  update it regularly but not preemptively.
- add instructions to use caveman always.
- add very explicit instructions to keep new logic OUT of MapScreen composable.
- keep it simple and don't over complicate it.

read in docs/.md
Pick the next available task in order. Previous completed tasks have strikethrough.
Work on this task and adhere to instructions. Once task is complete, edit the doc to strikethrough
the work you've done so the next agent can continue.
Keep architecture clean and make sure to keep new logic implementations OUT of MapScreen composable.

Read in /Users/dan/Documents/MapApp-Android/docs/ios/agent-work.md
The android project is at /Users/dan/Documents/MapApp-Android/
this is your source of truth for implementation.
You are tasked with implementing the next available task for this listed feature.
Read the docs it tells you to read so you understand the project.
follow all instructions carefully, especially the agent workflow and the planning phase. avoid
temporary implementations and prefer to do proper full implementations unless not possible in which
case you need to make notes.
Only run the tests you need to, not all test. all tests will be run at the end of each slice.

read and review your changes for the entire .

1. is there anything that can be refactored and tidied up?
2. is there anything in this group of changes that is missing from the android version (that is also
   not covered by other tasks)?
   be sure to be critical and review your work as though it was someone elses

The android project is at /Users/dan/Documents/MapApp-Android/
this is your source of truth for implementation. We are working on the iOS port/rewrite of that
project.
Read in 
