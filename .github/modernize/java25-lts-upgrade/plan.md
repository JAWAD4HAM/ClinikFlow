# Modernization Plan: Java 25 LTS Runtime Upgrade

**Project**: MedAgenda

---

## Technical Framework

- **Language**: Java 21 (current); Java 25 LTS (target)
- **Framework**: JavaFX 21.0.11 (no Spring framework detected)
- **Build Tool**: Apache Maven
- **Database**: H2
- **Key Dependencies**: JavaFX, JUnit Jupiter, H2

---

## Overview

Upgrade the MedAgenda Java/Maven application to the newest generally available Java LTS release, Java 25, after confirming its GA/LTS status and validating project tooling compatibility.

The upgrade will:

- Move Maven compilation and runtime configuration to Java 25.
- Verify Maven, compiler, JavaFX, and test tooling compatibility.
- Update directly related CI, container/runtime, deployment, and documentation files when present.
- Preserve application behavior and validate builds and relevant tests.

Unrelated assessment findings are intentionally excluded from this plan.

---

## Migration Impact Summary

| Application | Original Runtime | Target Runtime | Authentication | Comments |
|-------------|------------------|----------------|----------------|----------|
| MedAgenda | Java 21 | Java 25 LTS | Not applicable | Maven upgrade only |

---

## Execution Readiness

**Status**: Ready

**Blocking decisions**:
- None. The target is explicitly approved as Java 25. GA/LTS verification is a validation step, not a target decision.

---

## Open Questions & Questionnaire

- [x] Q: Upgrade target? → A: Java 25 LTS
- [x] Q: Verify GA/LTS status and tooling compatibility? → A: Yes, as part of the upgrade task
- [x] Q: Infrastructure provisioning? → A: No; code and configuration only
- [x] Q: Integration testing? → A: No separate Azure integration environment; use relevant project tests and mock mode if integration behavior is tested
- [x] Q: Security/CVE remediation task? → A: Yes, include the default security scan/remediation task
- [x] Q: Deployment target? → A: No deployment provisioning requested
- [x] Q: Containerization? → A: No separate containerization task requested; update an existing container configuration only if present

---

## Constraints and Scope

- Scope is limited to the Java 25 runtime upgrade and directly related Maven, CI, container/runtime, deployment, documentation, test, and validation changes.
- Confirm Java 25 as GA and LTS from authoritative public information before implementation.
- Do not upgrade Spring Boot or Spring Framework; none is detected.
- Do not migrate unrelated socket, system-property, or cloud-readiness findings.
