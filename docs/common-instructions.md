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
