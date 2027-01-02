# kind: progress

A long job's steps.

Required: rows. Options: cancel, steps.

```yaml
- { id: p, kind: progress, rows: $.t, steps: [ Read, Check, Write ] }
```

Mistake: Only in a page of an application: it draws a running job.
