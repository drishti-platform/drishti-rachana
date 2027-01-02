# kind: image

A picture with alternative text.

Required: alt, src. Options: caption, decorative, fit, link.

```yaml
- { id: i, kind: image, src: "'logo'", alt: Logo }
```

Mistake: `alt` is required; `src` is a handle the host resolves, not a web address.
