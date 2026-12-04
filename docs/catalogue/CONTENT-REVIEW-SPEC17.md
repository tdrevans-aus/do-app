# Spec 17 catalogue content review

For Tim and Gareth. Drafted by the Spec 17 foundation build agent, 2 Dec 2026 (AWST). Every field that changed between catalogue version 2 (schema 2, on `do/spec-16-list-import-voice`) and catalogue version 3 (schema 3, this branch), with the old text, the new text and why. Generated from the two assets, so it lists every change; the reasons are the builder's.

Rules applied (Spec 17 section A and the 2 Dec decision): customer-facing text in US English; words that work anywhere; US advice when in doubt; no emergency numbers; Spec 15's safety wording kept (translated to US English, not weakened). Internal docs stay in Australian English.

There is no separate "how" field in the catalogue: each job's how-to and safety steps are part of its `why` (the website splits them out for "Doing it safely"). So title and why are the fields reviewed below.

## Summary

- 34 of 60 jobs changed wording: 22 titles and 28 whys. Each went up one `version`.
- 10 topic names changed, 4 of them with new ids (the website's addresses).
- Defaults: **none changed**. Every job's default (`every`) is the interval it had. Places where the local rules used to differ (the NSW safety switch rule of 6 months) now get the shared default; see "Removed local rules".
- 20 local rules (Australian overlay lines), 1 hidden-by-place entry and 7 Australia-only availabilities removed.
- New: `every` and `choices` on all 60 jobs, `recommendNote` on 7 safety jobs, and sources on all 40 topics.
- Keywords: US words added (tire, GFCI, HVAC filter, water heater, deworm, pet license, eye exam, 401k, DMV and so on); "rego", "car rego", "ato" and "logbook service" removed. Australian spellings stay as extra matches, as keywords are never shown.
- Sources: 2 or 3 per topic, US first. I could not open any page from the build machine (its network blocks these sites), so each link was checked against a web search index instead (the page appears in the index at that address). Two were flagged: the American Bar Association home page for "Your will" (replaced on 3 Dec 2026, see "Launch prep" under Sources), and the NCSC "Top tips for staying secure online" collection page (`https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online`), whose sub-page was found but not the page itself. Please click through every link before release.

## Things to decide

1. **Flu vaccine choices** are every year, 2 years or 3 years, with the note "Health services advise a flu vaccine every year." The spec asks for 3 to 5 choices; less-often flu shots are poor advice, but "less often is better than never" is the decision. Alternative: allow fewer choices for this job only.
2. **Tax return choices** are every 3 months, 6 months or a year. More often suits people who pay estimated tax or start early; the title still says "Do your tax return". Alternative: year only, plus 6 months and 2 years.
3. **Safety switch default** stays every 3 months, with the note "Advice ranges from monthly to every 6 months." US guidance (CPSC, ESFI) says monthly; Australian state guidance says 3 to 6 months. The spec's "sensible middle" wins over "US when in doubt" here. Alternative: monthly, in line with US advice.
4. **The tax return's month** stays July (`suggestedMonth: 7`, from the Australian tax year). With no regions this is now everyone's suggested month; in the US the deadline is in April. Not changed here because it isn't text; worth a decision (for example, no month).
5. **The flu vaccine** has no suggested month (as before), so it is no longer limited to Australia's season. Fine as it is.
6. **"Super"** now appears in shared text (in "(401(k), pension or super)", as the decision says), so it was taken off the banned-words list in the converter and the tests.

## Titles and whys

| Job | Field | Old | New | Why |
| --- | --- | --- | --- | --- |
| `home-smoke-alarm-test` | why | A working alarm gives you early warning of a fire. Press the test button with a broom handle rather than climbing on a chair, and call a licensed electrician if a mains-powered alarm fails. | A working alarm gives you early warning of a fire. Press the test button with a broom handle rather than climbing on a chair, and call a licensed electrician if a hardwired (mains-powered) alarm fails. | US English: hardwired is the US word; (mains-powered) kept so it reads anywhere. Spec 15 safety wording kept. |
| `home-smoke-alarm-expiry` | title | Check smoke alarm expiry dates | Check smoke alarm expiration dates | US English: expiration date. |
| `home-smoke-alarm-expiry` | why | Alarms lose sensitivity with age and are usually replaced after 10 years. Check the date on each one and replace any replaceable battery every year; mains-powered alarms need a licensed electrician to replace them. | Alarms lose sensitivity with age and are usually replaced after 10 years. Check the date on each one and replace any replaceable battery every year; hardwired (mains-powered) alarms need a licensed electrician to replace them. | As the smoke alarm test: hardwired (mains-powered). |
| `home-safety-switch-test` | title | Test the safety switches | Test the GFCI outlets and safety switches | US first: GFCI outlets are what US homes have; safety switch kept for the UK and Australia. |
| `home-safety-switch-test` | why | Pressing the test button on each safety switch (RCD or GFCI) confirms it will cut the power in a fault. If one won't trip or won't reset, call a licensed electrician. | Pressing the test button on each GFCI outlet or safety switch (RCD) confirms it will cut the power in a fault. If one won't trip or won't reset, call a licensed electrician. | Names both GFCI outlets and safety switches (RCD), so it works anywhere. Safety wording kept. |
| `home-gutters-clean` | why | Blocked gutters can overflow into the roof and walls. If you do it yourself, use a stable ladder, don't go up alone and keep clear of power lines; book someone for a second storey or a steep roof. | Blocked gutters can overflow into the roof and walls. If you do it yourself, use a stable ladder, don't go up alone and keep clear of power lines; hire a professional for a second story or a steep roof. | US English: story (not storey); 'hire a professional' is plainer than 'book someone'. Safety points kept. |
| `home-aircon-filter-clean` | title | Clean the air-con filters | Clean or replace the air conditioner filters | US English: air conditioner; US systems mostly replace filters, so 'clean or replace'. |
| `home-aircon-filter-clean` | why | Clean filters help the unit run well; your manual says how often. Switch it off first, use a stable step ladder, and leave anything beyond the filters to a licensed technician. | Clean filters help the system run well; your manual says how often. Switch it off first, use a stable step ladder, and leave anything beyond the filters to a licensed technician. | 'System' fits central air as well as split units. Safety wording kept. |
| `home-aircon-service` | title | Book an air-con service | Book an air conditioner service | US English: air conditioner (not air-con). |
| `home-hot-water-check` | title | Check the hot water system | Check the water heater | US English: water heater (understood everywhere). |
| `home-hot-water-check` | why | Look around the unit for leaks, rust or scorch marks. If the maker's guide says to ease the relief valve lever, do it gently and keep clear of the hot water. Leave gas, electrical and valve repairs to a licensed plumber or electrician, and call your gas emergency line if you smell gas. | Look around the unit for leaks, rust or scorch marks. If the manufacturer's instructions say to test the relief valve lever, lift it gently and keep clear of the hot water. Leave gas, electrical and valve repairs to a licensed plumber or electrician, and call your gas company's emergency line if you smell gas. | US English: manufacturer's instructions; 'test the relief valve lever, lift it gently' says the same as 'ease'. Gas line kept (it names no number). |
| `home-termite-inspection` | why | Termite damage can go unseen for a long time, and a yearly inspection is the common advice where termites are a risk. Book a licensed inspector rather than disturbing or spraying them yourself. | Termite damage can go unseen for a long time, and a yearly inspection is the common advice if termites are a risk where you live. Book a licensed inspector rather than disturbing or spraying them yourself. | Decision wording: 'if termites are a risk where you live'. |
| `home-roof-check` | why | From the ground, look for damaged tiles or sheets (binoculars help); don't climb onto the roof. Check the roof space from the hatch with a light. Before going in, switch off at the main switch (fuse box); step only on joists. If unsure, leave it to a professional. | From the ground, look for damaged shingles, tiles or sheets (binoculars help); don't climb onto the roof. Check the attic from the hatch with a flashlight. Before going in, turn off the main breaker (fuse box); step only on joists. If unsure, leave it to a professional. | US English: shingles, attic, flashlight, main breaker. Every Spec 15 roof safety point kept; 270 characters, as before. |
| `home-leak-check` | why | Look under sinks, around toilets and taps, and at the hot water system's overflow pipe for drips, damp, stains or a musty smell. Call a licensed plumber to fix what you find. | Look under sinks, around toilets and faucets, and at the water heater's overflow pipe for drips, damp, stains or a musty smell. Call a licensed plumber to fix what you find. | US English: faucets, water heater. |
| `home-water-meter-test` | why | Turn off every tap and water-using appliance, including irrigation, and let toilets finish filling. Read the water meter, then again after an hour without using water. If it has moved, or its small leak dial is turning, call a licensed plumber. | Turn off every faucet and water-using appliance, including sprinklers, and let toilets finish filling. Read the water meter, then again after an hour without using water. If it has moved, or its small leak indicator is turning, call a licensed plumber. | US English: faucet, sprinklers, leak indicator (the US meter term). |
| `renter-contents-insurance` | title | Review your contents insurance | Review your renters insurance | US English: renters insurance; contents insurance named in the why so it reads anywhere. |
| `renter-contents-insurance` | why | Your landlord's insurance usually won't cover your belongings, so check your cover still fits. | Your landlord's insurance usually won't cover your belongings, so check your renters (contents) insurance still fits. | Names both renters and contents insurance. |
| `renter-repairs-list` | title | Send your repairs list to your agent or landlord | Send your repairs list to your landlord or property manager | US English: property manager (an 'agent' in the US is a sales agent). |
| `renter-report-problems` | title | Report leaks, roof or gutter problems to your agent or landlord | Report leaks, roof or gutter problems to your landlord or property manager | As above: landlord or property manager. |
| `renter-condition-photos` | why | Photos of the condition can help if there is a dispute about your deposit later. | Photos of the condition can help if there is a dispute about your security deposit later. | US English: security deposit (bond is the Australian word; it was in the Australian overlay). |
| `car-service` | why | Regular servicing keeps the car safe and may protect your warranty. Follow the maker's service schedule. | Regular servicing keeps the car safe and may protect your warranty. Follow the manufacturer's service schedule. | US English: manufacturer's (not maker's). |
| `car-tyre-pressure` | title | Check the tyre pressures | Check the tire pressures | US English: tire. |
| `car-tyre-pressure` | why | Correct pressure helps braking, handling and fuel use. Check when cold, spare included. | Correct pressure helps braking, handling and fuel economy. Check when the tires are cold, spare included. | US English: fuel economy; tires. |
| `car-tyre-rotation` | title | Check the tread and rotate the tyres | Check the tread and rotate the tires | US English: tires. |
| `car-tyre-rotation` | why | Rotating the tyres helps them wear evenly, and the tread must stay above the legal minimum. Your manual says how often; have a tyre shop or mechanic do the rotation. | Rotating the tires helps them wear evenly, and the tread must stay above the legal minimum. Your manual says how often; have a tire shop or mechanic do the rotation. | US English: tire shop. |
| `car-wiper-blades` | why | Worn blades smear the windscreen and make it hard to see in rain. | Worn blades smear the windshield and make it hard to see in rain. | US English: windshield. |
| `kids-health-check` | title | Book a health check for the kids | Book a checkup for the kids | US English: checkup. |
| `kids-health-check` | why | Regular checks help spot issues early. Ask your doctor or nurse how often. | Regular checkups help spot issues early. Ask your child's doctor how often. | US English: checkups; 'your child's doctor' covers pediatricians and family doctors (no nurse line, which was Australian). |
| `kids-dentist` | title | Book the kids' dental check-up | Book the kids' dental checkup | US English: checkup. |
| `kids-dentist` | why | Regular check-ups catch problems early. Your dentist can advise how often. | Regular checkups catch problems early. Your dentist can advise how often. | US English: checkups. |
| `kids-immunisation-check` | title | Check the kids' immunisations | Check the kids' vaccinations | US English, and plainer: vaccinations (no immunisation/immunization spelling). |
| `kids-school-forms` | title | Sort out school and care forms | Sort out school and childcare forms | US English: childcare. |
| `kids-emergency-contacts` | why | Schools and carers need current numbers and medical details if something happens. | Schools and caregivers need current numbers and medical details if something happens. | US English: caregivers. |
| `pets-worming` | title | Worm the pets | Deworm the pets | US English: deworm. |
| `pets-worming` | why | Regular worming protects your pet and your family. Ask your vet which product and how often. | Regular deworming protects your pet and your family. Ask your vet which product and how often. | US English: deworming. |
| `pets-vet-check` | title | Book the yearly vet check | Book a vet checkup | 'Yearly' dropped: people can now choose how often. |
| `pets-vet-check` | why | A regular check-up can find problems before they become serious. | A regular checkup can find problems before they become serious. | US English: checkup. |
| `pets-council-registration` | title | Renew pet registration | Renew the pet license or registration | US first: pet license (US), registration (elsewhere). |
| `pets-council-registration` | why | Many places require cats and dogs to be registered, and rules and renewal dates vary. | Many places require cats and dogs to be licensed or registered, and rules and renewal dates vary. | Names licensed or registered. |
| `health-dentist` | title | Book a dental check-up | Book a dental checkup | US English: checkup. |
| `health-dentist` | why | Regular check-ups catch problems early. Your dentist can tell you how often you need one. | Regular checkups catch problems early. Your dentist can tell you how often you need one. | US English: checkups. |
| `health-eye-test` | title | Book an eye test | Book an eye exam | US English: eye exam. |
| `health-eye-test` | why | Eye tests check your vision and eye health. Ask your optometrist how often. | Eye exams check your vision and eye health. Ask your eye doctor how often. | US English: eye exams; 'eye doctor' covers optometrists and ophthalmologists. |
| `health-gp-checkup` | title | Book a check-up with your doctor | Book a checkup with your doctor | US English: checkup. |
| `health-gp-checkup` | why | A regular check-up is a chance to review your health. Ask your doctor how often is right for you. | A regular checkup is a chance to review your health. Ask your doctor how often is right for you. | US English: checkup. |
| `health-first-aid-kit` | why | Replace used items and take expired medicines to a pharmacy for safe disposal. | Replace used items and take expired medicines to a pharmacy or take-back site for safe disposal. | US first: take-back sites are the US way; pharmacy kept. |
| `money-drivers-licence` | title | Check your driver's licence expiry | Check your driver's license expiration date | US English: license, expiration date. |
| `money-drivers-licence` | why | Driving on an expired licence can mean fines. Renewal periods vary, so check yours. | Driving on an expired license can mean fines. Renewal periods vary, so check yours. | US English: license. |
| `money-passport-expiry` | title | Check your passport expiry | Check your passport expiration date | US English: expiration date. |
| `money-super-check` | why | Checking your balance, fees and any insurance, and finding old accounts, can make a big difference. | Checking the balance, fees and any insurance in your retirement savings (401(k), pension or super), and finding old accounts, can make a big difference. | Decision wording: '(401(k), pension or super)'. |

## Topic names and ids

| Topic | Old | New | Why |
| --- | --- | --- | --- |
| safety-switches | `safety-switches` Safety switches | `safety-switches` GFCI and safety switches | US first: GFCI. |
| air-con | `air-con` Air-con | `air-conditioning` Air conditioning | US English; id renamed so the website's address reads in US English. |
| hot-water | `hot-water` Hot water system | `water-heater` Water heater | US English: water heater; id renamed. |
| contents-insurance | `contents-insurance` Contents insurance | `renters-insurance` Renters insurance | US English: renters insurance; id renamed. |
| tyres | `tyres` Tyres | `tires` Tires | US English: tires; id renamed. |
| kids-check-ups | `kids-check-ups` Kids' check-ups | `kids-check-ups` Kids' checkups | US English: checkups (id unchanged). |
| pet-id | `pet-id` Microchip and registration | `pet-id` Microchip and pet license | US first: pet license. |
| eye-tests | `eye-tests` Eye tests | `eye-tests` Eye exams | US English: eye exams (id unchanged). |
| check-ups | `check-ups` Check-ups | `check-ups` Checkups | US English: checkups (id unchanged). |
| id-documents | `id-documents` Licence and passport | `id-documents` Driver's license and passport | US English: driver's license. |

Topic ids are not stored on reminders or in list codes, so renaming them is safe in the app. On the website they are page addresses (`/stuff-you-should-do/tires/`); nothing is live yet.

## Removed local rules

All removed by Spec 17 (no location). Anything still worth saying for everyone moved into the shared words or the topic's sources line ("Advice varies by place; check your local ...").

| Job | Place | Old rule | Now |
| --- | --- | --- | --- |
| `home-smoke-alarm-test` | AU | Rules on alarm type and placement vary, so check your state's. | Removed. Default: Every month. |
| `home-smoke-alarm-expiry` | AU | Check your state's rules. | Removed. Default: Every year. |
| `home-safety-switch-test` | AU | Check your state's recommended interval. | Removed. Default: Every 3 months. |
| `home-safety-switch-test` | AU-NSW | every 6 months; NSW guidance says at least every 6 months. | Removed. Default: Every 3 months. |
| `home-gutters-clean` | AU | Clear gutters also leave less dry fuel for embers in bushfire season. | Removed. Default: Every 6 months. |
| `home-roof-check` | AU | Use a torch, and turn the power off at the switchboard before going in. | Removed. Default: Every year. |
| `renter-inspection-prep` | AU | How often they happen varies by state. | Removed. Default: Every 3 months. |
| `renter-lease-end-check` | AU | Notice rules vary by state. | Removed. Default: Every year. |
| `renter-condition-photos` | AU | That includes getting your bond back. | Removed. Default: Every year. |
| `car-rego-renewal` | AU | Without it you may have no compulsory third party (CTP) cover. Check your state's rules. | Removed. Default: Every year. |
| `kids-health-check` | AU | A child health nurse can help too. | Removed. Default: Every year. |
| `kids-school-forms` | AU | Check your state's rules. | Removed. Default: Every year. |
| `pets-microchip-details` | AU | Check your state's rules. | Removed. Default: Every year. |
| `pets-council-registration` | AU | In Australia it's usually your local council, and rules vary by state. | Removed. Default: Every year. |
| `health-skin-check` | AU | Australia has one of the highest rates of skin cancer in the world. | Removed. Default: Every year. |
| `money-tax-return` | AU | The tax year ends on 30 June, and returns you lodge yourself are due by 31 October. | Removed. Default: Every year. |
| `money-drivers-licence` | AU | Renewal periods vary by state. | Removed. Default: Every year. |
| `money-super-check` | AU | In Australia that's your super, including any lost super. | Removed. Default: Every year. |
| `money-will-review` | AU | A trustee service can also help. | Removed. Default: Every 3 years. |
| `money-energy-plan-compare` | AU | Retail choice varies by state, so check what applies. | Removed. Default: Every year. |
| `money-energy-plan-compare` | AU-WA, AU-TAS, AU-NT | Hidden there | Shown everywhere; the why already says "where you can choose your provider". |
| `home-termite-inspection` | outside AU | Shown only in AU | Shown everywhere. |
| `car-rego-renewal` | outside AU | Shown only in AU | Shown everywhere. |
| `kids-school-forms` | outside AU | Shown only in AU | Shown everywhere. |
| `pets-council-registration` | outside AU | Shown only in AU | Shown everywhere. |
| `health-flu-vaccine` | outside AU | Shown only in AU | Shown everywhere. |
| `money-tax-return` | outside AU | Shown only in AU | Shown everywhere. |
| `money-health-insurance-review` | outside AU | Shown only in AU | Shown everywhere. |

`rulesVary` (the "Rules vary by place" tag) is gone from every job.

## How often: defaults and choices

The default is the old interval in every case. Choices run from most to least often. A `recommendNote` shows when someone picks other than the default.

| Job | Default | Choices | Note |
| --- | --- | --- | --- |
| `home-smoke-alarm-test` | Every month | month, 3 months, 6 months, year | Most fire services say test smoke alarms monthly. |
| `home-smoke-alarm-expiry` | Every year | 6 months, year, 2 years | Most fire services say check them and replace batteries yearly. |
| `home-safety-switch-test` | Every 3 months | month, 3 months, 6 months, year | Advice ranges from monthly to every 6 months. |
| `home-gutters-clean` | Every 6 months | 3 months, 6 months, year, 2 years |  |
| `home-aircon-filter-clean` | Every 3 months | month, 2 months, 3 months, 6 months |  |
| `home-aircon-service` | Every year | 6 months, year, 2 years |  |
| `home-hot-water-check` | Every year | 6 months, year, 2 years |  |
| `home-termite-inspection` | Every year | year, 2 years, 3 years |  |
| `home-dryer-vent-clean` | Every year | 3 months, 6 months, year, 2 years | Fire safety groups say clean the vent at least once a year. |
| `home-roof-check` | Every year | 6 months, year, 2 years |  |
| `home-leak-check` | Every 6 months | 3 months, 6 months, year |  |
| `home-water-meter-test` | Every 6 months | 3 months, 6 months, year |  |
| `renter-inspection-prep` | Every 3 months | 3 months, 6 months, year |  |
| `renter-lease-end-check` | Every year | 6 months, year, 2 years |  |
| `renter-contents-insurance` | Every year | 6 months, year, 2 years |  |
| `renter-repairs-list` | Every 3 months | month, 3 months, 6 months |  |
| `renter-report-problems` | Every year | 3 months, 6 months, year |  |
| `renter-condition-photos` | Every year | 6 months, year, 2 years |  |
| `car-rego-renewal` | Every year | 3 months, 6 months, year, 2 years |  |
| `car-service` | Every year | 3 months, 6 months, year |  |
| `car-tyre-pressure` | Every month | 2 weeks, month, 2 months, 3 months | Tire safety groups say check the pressures monthly. |
| `car-tyre-rotation` | Every 6 months | 3 months, 6 months, year |  |
| `car-wiper-blades` | Every year | 6 months, year, 2 years |  |
| `car-fluids-check` | Every month | month, 3 months, 6 months |  |
| `car-insurance-renewal` | Every year | 6 months, year, 2 years |  |
| `kids-health-check` | Every year | 6 months, year, 2 years |  |
| `kids-dentist` | Every 6 months | 3 months, 6 months, year |  |
| `kids-immunisation-check` | Every year | 6 months, year, 2 years |  |
| `kids-school-forms` | Every year | 3 months, 6 months, year |  |
| `kids-emergency-contacts` | Every 6 months | 3 months, 6 months, year |  |
| `kids-car-seat-check` | Every 3 months | month, 3 months, 6 months | Car seat experts say check the fit often, as children grow fast. |
| `kids-clothes-shoes-sizes` | Every 6 months | 3 months, 4 months, 6 months |  |
| `pets-worming` | Every 3 months | month, 3 months, 6 months |  |
| `pets-flea-tick` | Every month | month, 2 months, 3 months |  |
| `pets-vaccinations` | Every year | year, 2 years, 3 years |  |
| `pets-vet-check` | Every year | 6 months, year, 2 years |  |
| `pets-microchip-details` | Every year | 6 months, year, 2 years |  |
| `pets-council-registration` | Every year | year, 2 years, 3 years |  |
| `health-dentist` | Every 6 months | 3 months, 6 months, year, 2 years |  |
| `health-skin-check` | Every year | 6 months, year, 2 years |  |
| `health-eye-test` | Every 2 years | year, 2 years, 3 years, 5 years |  |
| `health-gp-checkup` | Every year | 6 months, year, 2 years, 3 years |  |
| `health-flu-vaccine` | Every year | year, 2 years, 3 years | Health services advise a flu vaccine every year. |
| `health-prescriptions-check` | Every 3 months | month, 2 months, 3 months, 6 months |  |
| `health-first-aid-kit` | Every year | 6 months, year, 2 years |  |
| `money-tax-return` | Every year | 3 months, 6 months, year |  |
| `money-insurance-renewals` | Every year | 6 months, year, 2 years |  |
| `money-health-insurance-review` | Every year | 6 months, year, 2 years |  |
| `money-drivers-licence` | Every year | 6 months, year, 2 years |  |
| `money-passport-expiry` | Every year | year, 2 years, 5 years |  |
| `money-subscriptions-review` | Every 3 months | month, 3 months, 6 months, year |  |
| `money-super-check` | Every year | 6 months, year, 2 years |  |
| `money-will-review` | Every 3 years | year, 2 years, 3 years, 5 years |  |
| `money-energy-plan-compare` | Every year | 6 months, year, 2 years |  |
| `digital-password-check` | Every 6 months | 3 months, 6 months, year |  |
| `digital-phone-backup` | Every month | week, month, 3 months |  |
| `digital-computer-backup` | Every month | week, month, 3 months |  |
| `digital-update-devices` | Every month | week, month, 3 months |  |
| `digital-app-permissions` | Every 6 months | 3 months, 6 months, year |  |
| `digital-account-recovery` | Every year | 6 months, year, 2 years |  |

## Sources

New in Spec 17. US first, then the UK or Australia where useful. "Checked" means the page was found at that address in a web search index on 2 Dec 2026; none could be opened directly from the build machine.

Label change (QA, 2 Dec 2026): a source from outside the US names its country in brackets, the same way as "NHS (UK)". "Energy Made Easy (Australian Government)" became "Energy Made Easy (Australia)", and "Moneysmart (Australian Government)" became "Moneysmart (Australia)". No other label used the "(... Government)" pattern. The GOV.UK labels already name the country, so they are unchanged. The asset was regenerated with `convert_sysd.py`; only these two labels changed.

| Topic | Sources | Local line | Checked |
| --- | --- | --- | --- |
| Smoke alarms | [U.S. Fire Administration: Smoke alarms](https://www.usfa.fema.gov/prevention/home-fires/prepare-for-fire/smoke-alarms/)<br>[NFPA: Installing and maintaining smoke alarms](https://www.nfpa.org/education-and-research/home-fire-safety/smoke-alarms/installing-and-maintaining-smoke-alarms) | Advice varies by place; check your local fire department or fire service. | Yes (search index) |
| GFCI and safety switches | [Electrical Safety Foundation: GFCIs](https://www.esfi.org/ground-fault-circuit-interrupters-gfci/)<br>[U.S. Consumer Product Safety Commission: GFCI fact sheet](https://www.cpsc.gov/s3fs-public/099_0.pdf) | Advice varies by place; check your local electrical safety regulator. | Yes (search index) |
| Roof and gutters | [OSHA: Portable ladder safety](https://www.osha.gov/sites/default/files/publications/PORTABLE_LADDER_QC.pdf)<br>[U.S. Consumer Product Safety Commission: Ladder safety](https://onsafety.cpsc.gov/blog/2011/12/03/ladder-safety-101/) | Advice varies by place; check your local building or safety authority. | Yes (search index) |
| Air conditioning | [U.S. Department of Energy: Home cooling](https://www.energy.gov/sites/default/files/2016/11/f34/HomeCooling101.pdf)<br>[U.S. Department of Energy: Energy Saver guide](https://www.energy.gov/sites/default/files/2022-08/energy-saver-guide-2022.pdf) | Advice varies by place; check your local energy agency. | Yes (search index) |
| Water leaks | [EPA WaterSense: Fix a Leak Week](https://www.epa.gov/watersense/fix-leak-week)<br>[EPA WaterSense: Home maintenance](https://www.epa.gov/watersense/home-maintenance) | Advice varies by place; check your local water utility. | Yes (search index) |
| Water heater | [U.S. Department of Energy: Home energy checklist](https://www.energy.gov/cmei/femp/home-energy-checklist)<br>[U.S. Department of Energy: Energy Saver guide](https://www.energy.gov/sites/default/files/2022-08/energy-saver-guide-2022.pdf) | Advice varies by place; check your local energy agency or a licensed plumber. | Yes (search index) |
| Termites | [EPA: Termites, how to identify and control them](https://www.epa.gov/safepestcontrol/termites-how-identify-and-control-them)<br>[University of California IPM: Subterranean and other termites](https://ipm.ucanr.edu/home-and-landscape/subterranean-and-other-termites/)<br>[National Pesticide Information Center: Termites](https://npic.orst.edu/pest/termite.html) | Advice varies by place; check your local pest control licensing authority. | Yes (Source links run, 3 Dec 2026) |
| Clothes dryer | [U.S. Fire Administration: Clothes dryer fire safety](https://www.usfa.fema.gov/downloads/pdf/publications/clothes_dryer_fire_safety_flyer.pdf)<br>[U.S. Consumer Product Safety Commission: Overheated clothes dryers](https://www.cpsc.gov/s3fs-public/5022.pdf) | Advice varies by place; check your local fire department or fire service. | Yes (search index) |
| Inspections and condition | [USA.gov: Tenant rights](https://www.usa.gov/tenant-rights)<br>[GOV.UK: Guide to the Renters' Rights Act](https://www.gov.uk/government/publications/guide-to-the-renters-rights-act/guide-to-the-renters-rights-act) | Advice varies by place; check your local tenant rights agency. | Yes (search index) |
| Repairs | [USA.gov: Tenant rights](https://www.usa.gov/tenant-rights)<br>[GOV.UK: Making repairs (renting out a property)](https://www.gov.uk/renting-out-a-property/making-repairs) | Advice varies by place; check your local tenant rights agency. | Yes (search index) |
| Your lease | [USA.gov: Tenant rights](https://www.usa.gov/tenant-rights)<br>[GOV.UK: Guide to the Renters' Rights Act](https://www.gov.uk/government/publications/guide-to-the-renters-rights-act/guide-to-the-renters-rights-act) | Advice varies by place; check your local tenant rights agency. | Yes (search index) |
| Renters insurance | [NAIC: Protect your belongings with renters insurance](https://content.naic.org/article/consumer-insight-renting-your-home-protect-your-belongings-renters-insurance)<br>[NAIC: Understanding your homeowners or renters policy](https://content.naic.org/article/consumer-insight-understanding-your-homeowners-or-renters-policy) | Advice varies by place; check your local insurance regulator. | Yes (search index) |
| Car registration | [USA.gov: State motor vehicle services](https://www.usa.gov/state-motor-vehicle-services)<br>[GOV.UK: Tax your vehicle](https://www.gov.uk/vehicle-tax) | Advice varies by place; check your local motor vehicle agency. | Yes (search index) |
| Car service | [FuelEconomy.gov: Keeping your vehicle in shape](https://www.fueleconomy.gov/feg/maintain.jsp)<br>[NHTSA: Check for recalls](https://www.nhtsa.gov/recalls) | Advice varies by place; check your local motor vehicle agency. | Yes (search index) |
| Tires | [NHTSA: Tire safety](https://www.nhtsa.gov/vehicle-safety/tires)<br>[FuelEconomy.gov: Keeping your vehicle in shape](https://www.fueleconomy.gov/feg/maintain.jsp) | Advice varies by place; check your local road safety agency. | Yes (search index) |
| Quick car checks | [FuelEconomy.gov: Keeping your vehicle in shape](https://www.fueleconomy.gov/feg/maintain.jsp)<br>[NHTSA: Winter driving tips](https://www.nhtsa.gov/winter-driving-tips) | Advice varies by place; check your local road safety agency. | Yes (search index) |
| Car insurance | [NAIC: Auto insurance](https://content.naic.org/consumer/auto-insurance.htm)<br>[NAIC: What does auto insurance cover?](https://content.naic.org/article/what-you-should-know-about-auto-insurance-coverage) | Advice varies by place; check your local insurance regulator. | Yes (search index) |
| Kids' checkups | [HealthyChildren.org (AAP): Well-child visits](https://www.healthychildren.org/English/family-life/health-management/Pages/Well-Child-Care-A-Check-Up-for-Success.aspx)<br>[CDC: Recommended vaccines for young children](https://www.cdc.gov/vaccines/imz-schedules/child-easyread.html) | Advice varies by place; check your local health service. | Yes (search index) |
| Kids' teeth | [MouthHealthy (ADA): Your baby's first dental visit](https://www.mouthhealthy.org/life-stages/babies-and-kids/first-dental-visit-for-baby)<br>[American Academy of Pediatric Dentistry: Parent FAQ](https://www.aapd.org/resources/parent/faq/) | Advice varies by place; check your local health service. | Yes (search index) |
| School | [Ready.gov: Family communication plan](https://www.ready.gov/sites/default/files/2020-03/ready_family-communications-plan_parents.pdf)<br>[American Red Cross: Plan how to reach loved ones](https://www.redcross.org/about-us/news-and-events/news/2021/disasters-plan-on-how-to-get-in-touch-with-loved-ones.html) | Advice varies by place; check your local school or emergency management office. | Yes (search index) |
| Car seats | [NHTSA: Car seats and booster seats](https://www.nhtsa.gov/vehicle-safety/car-seats-and-booster-seats)<br>[HealthyChildren.org (AAP): Car seats](https://www.healthychildren.org/English/safety-prevention/on-the-go/Pages/Car-Safety-Seats-Information-for-Families.aspx) | Advice varies by place; check your local road safety agency. | Yes (search index) |
| Growing kids | [American Podiatric Medical Association: Buying children's footwear](https://www.apma.org/patients-and-the-public/tips-for-healthy-feet/buying-childrens-footwear/)<br>[HealthyChildren.org (AAP): Shoes for active toddlers](https://www.healthychildren.org/English/ages-stages/toddler/Pages/Shoes-for-Active-Toddlers.aspx) | Advice varies by place; check your local health service. | Yes (search index) |
| Worms, fleas and ticks | [Companion Animal Parasite Council: FAQs](https://www.petsandparasites.org/resources/faqs)<br>[AVMA: External parasites](https://www.avma.org/resources-tools/pet-owners/petcare/external-parasites) | Advice varies by place; check your local vet. | Yes (search index) |
| Vet visits | [AAHA: Preventive healthcare for pets](https://www.aaha.org/resources/preventive-healthcare-for-pets/)<br>[AVMA: Heartworm disease](https://www.avma.org/resources-tools/pet-owners/petcare/heartworm-disease) | Advice varies by place; check your local vet. | Yes (search index) |
| Microchip and pet license | [AVMA: Microchipping FAQs](https://www.avma.org/resources-tools/pet-owners/petcare/microchips-reunite-pets-families/microchipping-faq)<br>[AAHA: Pet microchipping FAQs](https://www.aaha.org/resources/pet-microchipping-faqs/) | Advice varies by place; check your local animal services. | Yes (search index) |
| Dentist | [MouthHealthy (ADA): Going to the dentist](https://www.mouthhealthy.org/dental-care/questions-about-going-to-the-dentist/)<br>[CDC: Oral health tips for adults](https://www.cdc.gov/oral-health/prevention/oral-health-tips-for-adults.html)<br>[NHS (UK): Dental checkups](https://www.nhs.uk/live-well/healthy-teeth-and-gums/dental-check-ups/) | Advice varies by place; check your local health service. | Yes (search index) |
| Skin checks | [American Academy of Dermatology: How to check your skin](https://www.aad.org/public/diseases/skin-cancer/check-skin)<br>[American Cancer Society: Skin self-exams](https://www.cancer.org/cancer/risk-prevention/sun-and-uv/skin-exams.html) | Advice varies by place; check your local health service. | Yes (search index) |
| Eye exams | [American Academy of Ophthalmology: Eye exam basics](https://www.aao.org/eye-health/tips-prevention/eye-exams-101)<br>[NHS (UK): How often to have an eye test](https://www.nhs.uk/nhs-services/opticians/how-often-can-i-have-a-free-nhs-eye-test/) | Advice varies by place; check your local health service. | Yes (search index) |
| Checkups | [MyHealthfinder: Preventive care for you](https://odphp.health.gov/myhealthfinder)<br>[MyHealthfinder: Get screened](https://odphp.health.gov/myhealthfinder/doctor-visits/screening-tests/get-screened) | Advice varies by place; check your local health service. | Yes (search index) |
| Flu vaccine | [CDC: Who needs a flu vaccine](https://www.cdc.gov/flu/vaccines/vaccinations.html)<br>[CDC: Key facts about the flu vaccine](https://www.cdc.gov/flu/vaccines/keyfacts.html) | Advice varies by place; check your local health service. | Yes (search index) |
| Medicines and first aid | [FDA: Disposing of unused medicines](https://www.fda.gov/consumers/consumer-updates/where-and-how-dispose-unused-medicines)<br>[American Red Cross: Make a first aid kit](https://www.redcross.org/get-help/how-to-prepare-for-emergencies/anatomy-of-a-first-aid-kit.html) | Advice varies by place; check your local pharmacy or health service. | Yes (search index) |
| Tax return | [IRS: When to file](https://www.irs.gov/filing/individuals/when-to-file)<br>[IRS: Get ready to file your taxes](https://www.irs.gov/individuals/get-ready-to-file-your-taxes) | Advice varies by place; check your local tax authority. | Yes (search index) |
| Insurance | [NAIC: How does insurance work?](https://content.naic.org/consumer/how-does-insurance-work)<br>[HealthCare.gov: Compare plans every year](https://www.healthcare.gov/comparing-plans-to-re-enroll/) | Advice varies by place; check your local insurance regulator. | Yes (search index) |
| Driver's license and passport | [U.S. State Department: Passports](https://travel.state.gov/en/passports.html)<br>[USA.gov: State motor vehicle services](https://www.usa.gov/state-motor-vehicle-services)<br>[GOV.UK: Driving and transport](https://www.gov.uk/browse/driving) | Advice varies by place; check your local motor vehicle agency or passport office. | Yes (search index) |
| Bills and subscriptions | [CFPB: How do I stop automatic payments from my bank account?](https://www.consumerfinance.gov/ask-cfpb/how-do-i-stop-automatic-payments-from-my-bank-account-en-2023/)<br>[Energy Made Easy (Australia): Compare energy plans](https://www.energymadeeasy.gov.au/) | Advice varies by place; check your local consumer protection agency. | Yes (Source links run, 3 Dec 2026) |
| Retirement savings | [U.S. Department of Labor: A look at 401(k) plan fees](https://www.dol.gov/sites/dolgov/files/ebsa/about-ebsa/our-activities/resource-center/publications/401k-plan-fees.pdf)<br>[U.S. Department of Labor: Retirement Savings Lost and Found](https://lostandfound.dol.gov/) | Advice varies by place; check your local retirement savings regulator. | Yes (search index) |
| Your will | [National Institute on Aging: Getting your affairs in order checklist](https://www.nia.nih.gov/health/advance-care-planning/getting-your-affairs-order-checklist-documents-prepare-future)<br>[Moneysmart (Australia): Wills and powers of attorney](https://moneysmart.gov.au/plan-for-your-retirement/wills-and-powers-of-attorney) | Advice varies by place; check your local legal aid service or a lawyer. | Both blocked in the Source links run (NIA 405, human verification; Moneysmart 403, Cloudflare); found in the search index. No date. |
| Backups | [CISA: Individuals and families](https://www.cisa.gov/audiences/individuals-and-families)<br>[NCSC (UK): Back up your most important data](https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online/always-back-up-your-most-important-data) | Advice varies by place; check your local cyber security agency. | Yes (search index) |
| Account security | [CISA: Secure yourself and your family](https://www.cisa.gov/secure-our-world/secure-yourself-your-family)<br>[NCSC (UK): Top tips for staying secure online](https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online) | Advice varies by place; check your local cyber security agency. | Flag, not found at this exact address: https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online |
| Updates and permissions | [CISA: Secure Our World](https://www.cisa.gov/secure-our-world)<br>[NCSC (UK): Top tips for staying secure online](https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online) | Advice varies by place; check your local cyber security agency. | Flag, not found at this exact address: https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online |

### Launch prep: source links checked from GitHub Actions (3 Dec 2026)

The Source links workflow (`.github/workflows/source-links.yml`, `npm run check-sources` in `web/`) opens every source from a GitHub Actions runner. Its first runs found three problems, now fixed in `convert_sysd.py` and the regenerated asset. Only source lists changed: no job text, `version` or ordinal.

| Topic | Removed | Added | Why |
| --- | --- | --- | --- |
| Bills and subscriptions | FTC: Free trials, auto-renewals and subscriptions (`consumer.ftc.gov/articles/getting-and-out-free-trials-auto-renewals-and-negative-option-subscriptions`) | [CFPB: How do I stop automatic payments from my bank account?](https://www.consumerfinance.gov/ask-cfpb/how-do-i-stop-automatic-payments-from-my-bank-account-en-2023/) | The FTC page answered 404 to the runner. Two other consumer.ftc.gov pages on cancelling (2022 and 2023 consumer alerts) also answered 404, though all three are in the search index, so consumer.ftc.gov looks closed to automated requests. The CFPB page answered 200 and covers stopping recurring charges and cancelling the service. Energy Made Easy stays (the app QA test pins it). |
| Your will | American Bar Association home page; GOV.UK: Update your will | [State Bar of Wisconsin: Wills and estate planning](https://www.wisbar.org/forPublic/INeedInformation/Pages/Wills-Estate-Planning.aspx) first | The ABA link was only a home page. The State Bar of Wisconsin consumer page answered 200 (its page title is the generic "I Need Information"). Also tried: the ABA's wills page (403, Cloudflare) and the National Institute on Aging's "Getting your affairs in order" (405, human verification). Moneysmart (Australia) stays as the one non-US example; `Spec17QaFixesTest` pins it. GOV.UK was dropped to keep one non-US link. |
| Termites | University of Florida IFAS (`ask.ifas.ufl.edu/publication/IN1277`) | [University of California IPM: Subterranean and other termites](https://ipm.ucanr.edu/home-and-landscape/subterranean-and-other-termites/); [National Pesticide Information Center: Termites](https://npic.orst.edu/pest/termite.html) | The UF page, and the same publication on `edis.ifas.ufl.edu`, loop on redirects ("redirect count exceeded") from the runner. The page exists for browsers, but it can't be checked. Both new pages answered 200; UC IPM advises a professional inspection every 3 to 5 years. |

Final run: https://github.com/tdrevans-aus/do-app/actions/runs/47015022897 (75 URLs: 54 ok, 0 failed, 21 blocked or flaky).

**`sourcesChecked`.** The converter (`SOURCES_CHECKED`) sets `"sourcesChecked": "2026-12-03"` on the 22 topics whose every source answered ok in that run. The website shows "Last checked December 3, 2026." on those pages. These 22 topics are: smoke-alarms, air-conditioning, water-leaks, water-heater, termites, clothes-dryer, rental-inspections, rental-repairs, lease, car-registration, kids-teeth, school, growing-kids, pet-parasites, skin-checks, eye-tests, check-ups, tax, bills, backups, accounts and updates.

The other 18 topics have no date, because at least one source was blocked or flaky. Bot walls answer 403 to the runner; FDA redirects to its bot check page, which answers 404. These links probably work in a browser but can't be checked automatically:

| Topic | Blocked host (status) |
| --- | --- |
| safety-switches | www.esfi.org (403) |
| roof-gutters | onsafety.cpsc.gov (403) |
| renters-insurance | content.naic.org (403, 2 links) |
| car-service, tires, car-checks, car-seats | www.nhtsa.gov (403) |
| car-insurance | content.naic.org (403, 2 links) |
| insurance | content.naic.org (403) |
| kids-check-ups, dentist | www.cdc.gov (403) |
| flu-vaccine | www.cdc.gov (403, 2 links) |
| vet-visits, pet-id | www.aaha.org (403) |
| medicines | www.fda.gov (bot check page, 404) |
| id-documents | travel.state.gov (403) |
| retirement | www.dol.gov (403) |
| will | moneysmart.gov.au (403) |

**After QA's review (3 Dec 2026, `web/QA-REPORT-LAUNCH-PREP.md`, finding S1).** The State Bar of Wisconsin page is gone from "Your will". It covered one state's law and had a generic page title, and it had been chosen only because the runner could reach it. The US source is now the National Institute on Aging's "Getting Your Affairs in Order Checklist: Documents to Prepare for the Future" (`https://www.nia.nih.gov/health/advance-care-planning/getting-your-affairs-order-checklist-documents-prepare-future`). This is a federal, plain-English page that covers having a will and keeping it with your other papers. The address is from the search index. The runner gets a human verification page from it (405), so the topic stays undated. Moneysmart stays as the non-US example.

check-sources now also has a "moved, check by hand" outcome, for a page that answers only after a redirect to another site or to the site's home page (QA finding L2). Such a link doesn't fail the run, but its topic loses its date. The run after this change confirmed the dated topics; see the summary of that run.

To date these topics, someone needs to open the links by hand and then add the topics to `SOURCES_CHECKED`, or swap in sources that the runner can reach.

## Keywords

| Job | Removed | Added |
| --- | --- | --- |
| `home-smoke-alarm-expiry` |  | smoke alarm expiration |
| `home-safety-switch-test` |  | gfci, gfci outlet |
| `home-aircon-filter-clean` |  | ac filter, hvac filter, furnace filter |
| `home-aircon-service` |  | ac service, hvac service |
| `home-hot-water-check` |  | water heater, hot water heater |
| `home-roof-check` |  | roof shingles, attic |
| `home-leak-check` |  | leaking faucet, dripping faucet |
| `renter-contents-insurance` |  | renters insurance, renter's insurance |
| `renter-report-problems` |  | maintenance request |
| `renter-condition-photos` |  | move-in photos, security deposit |
| `car-rego-renewal` | rego, car rego | vehicle registration, registration renewal, dmv, license plate |
| `car-service` | logbook service | car maintenance, oil change service |
| `car-tyre-pressure` |  | tires |
| `car-tyre-rotation` |  | tire rotation, rotate tires, tire tread |
| `car-wiper-blades` |  | windshield wipers |
| `kids-health-check` |  | kids checkup, well-child visit |
| `kids-dentist` |  | pediatric dentist |
| `kids-immunisation-check` |  | kids shots, immunization, immunizations |
| `kids-school-forms` |  | enrollment forms |
| `pets-worming` | worming tablet | deworming, deworm the dog, deworm the cat, heartworm |
| `pets-council-registration` |  | pet license, dog license |
| `health-eye-test` |  | eye exam, eye doctor |
| `health-gp-checkup` | gp check-up | physical, annual physical, checkup |
| `health-flu-vaccine` |  | flu jab |
| `health-prescriptions-check` |  | refill |
| `money-tax-return` | ato | file taxes, do my taxes |
| `money-health-insurance-review` |  | open enrollment |
| `money-drivers-licence` |  | driver's license, drivers license, license renewal |
| `money-super-check` |  | 401k, 401(k), ira |
| `money-energy-plan-compare` |  | utility bill |

## Not changed

Ids, ordinals, categories, areas, `preTick`, `needsDate`, priorities, related jobs, alert levels, repeat-from, suggested months and times, and the health flags. Every job's interval (now its `every`).
