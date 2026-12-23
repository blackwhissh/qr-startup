# QR-71 — Test business continuity instructions

**Ticket:** [QR-71](https://github.com/blackwhissh/qr-startup/issues/86) · Cycle 13 Optional  
**Depends on:** QR-70

## Assumptions

- The overnight request to build all cycles is treated as selection of this optional work. No separate demand study was recorded.
- An owner, admin, manager, or the operator can save a draft and approve it.
- Staff see an approved procedure written for staff. A manager also sees a manager procedure. An owner sees every approved procedure.
- A simulated outage is `?outage=1`. That view hides drafts and the edit form, and it does not need the content service.
- Acknowledgement is stored once per person and procedure.

## Behavior

- `/manage/continuity` lists the procedures the signed-in role may read.
- The fallback contact is shown with the approved procedure.
