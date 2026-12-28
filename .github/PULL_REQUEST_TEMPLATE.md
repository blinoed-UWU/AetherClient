## Summary

Describe what changed and why.

## Checklist

- [ ] `./gradlew --no-daemon :bridge:build :client:checkstyleMain :client:checkstyleTest :client:test :agent:test` passes
- [ ] `./gradlew --no-daemon :launcher:desktopTest` passes (if launcher changed)
- [ ] `cd web && npm run build` passes (if web or catalog changed)
- [ ] Updated docs / `CHANGELOG.md` if behavior or version changed
