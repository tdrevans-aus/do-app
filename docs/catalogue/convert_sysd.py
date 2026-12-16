#!/usr/bin/env python3
"""Conversion of docs/catalogue/sysd-starter.json into the Stuff You Should Do asset.

Run from the repository root:

    python3 docs/catalogue/convert_sysd.py

It writes app/src/main/assets/catalogue/sysd.json. The starter file holds each job's
words (US English, worded to work anywhere: Spec 17). The editorial choices (priority,
how often and its choices, renewal dates, topics and their example sources, related
items and keywords) live in the tables below. Edit the starter or the tables and run it
again; the asset is committed and never edited by hand.

Spec 17 (Tim, 2 Dec 2026): no location. There are no local rules, no regions and no
hiding by place; each job has one default frequency (`every`) and a few `choices`, and
each topic has a few example `sources`, US first.
"""

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
SOURCE = ROOT / "docs" / "catalogue" / "sysd-starter.json"
TARGET = ROOT / "app" / "src" / "main" / "assets" / "catalogue" / "sysd.json"
# Spec 16: stable item numbers shared with the website (docs/web/LIST-FORMAT.md section 1).
ORDINALS = ROOT / "docs" / "catalogue" / "ordinals.json"
# Spec 17: the shared, append-only frequency table (index to key), read by both sides.
FREQUENCIES = ROOT / "docs" / "catalogue" / "frequencies.json"
# SYSD v3: topics (and their sources) for the expansion items in the starter file.
EXPANSION_TOPICS = ROOT / "docs" / "catalogue" / "sysd-expansion-topics.json"

# Spec 17: schema 3 (every, choices, recommendNote, topic sources; no local rules or
# regions). Catalogue version 4 adds the SYSD v3 expansion items, paidService and
# serviceType, and turns the live flu item into a general vaccines reminder.
# Spec 11b: schema 4 adds one-off date jobs (`oneOff`, `remindDaysBefore`); catalogue
# version 5 makes the rental inspection one.
SCHEMA = 4
CATALOGUE_VERSION = 5

# The starter file uses today's stored names; the asset uses Do's names.
ALERT_NAMES = {"STANDARD": "NORMAL", "CRITICAL": "LOUD", "PROMINENT": "ALARM"}

# The seven yearly renewals whose date belongs to the user (starter notes, Assumptions).
NEEDS_DATE = {
    "renter-lease-end-check",
    "renter-contents-insurance",
    "car-rego-renewal",
    "car-insurance-renewal",
    "pets-council-registration",
    "money-insurance-renewals",
    "money-health-insurance-review",
}

# Spec 17 section C: the first twelve entries of frequencies.json, fixed by the spec. The
# file may grow (append-only) but these never change.
SPEC_FREQUENCIES = ["week", "2weeks", "month", "2months", "3months", "4months", "6months",
                    "year", "2years", "3years", "5years", "10years"]
UNIT_DAYS = {"WEEK": 7, "MONTH": 30.4375, "YEAR": 365.25}

# Spec 17 (Tim, 2 Dec 2026): how often, per job. (default, choices from most to least
# often, recommendNote or None). The default is a sensible middle; US advice when in doubt.
# Choices are 3 to 5 keys including the default. A recommendNote is for safety jobs only
# and is shown when someone picks a choice other than the default.
FREQUENCY = {
    "home-smoke-alarm-test": ("month", ["month", "3months", "6months", "year"],
                              "Most fire services say test smoke alarms monthly."),
    "home-smoke-alarm-expiry": ("year", ["6months", "year", "2years"],
                                "Most fire services say check them and replace batteries yearly."),
    # US guidance says monthly, Australian state guidance every 3 to 6 months: the middle.
    "home-safety-switch-test": ("3months", ["month", "3months", "6months", "year"],
                                "Advice ranges from monthly to every 6 months."),
    "home-gutters-clean": ("6months", ["3months", "6months", "year", "2years"], None),
    "home-aircon-filter-clean": ("3months", ["month", "2months", "3months", "6months"], None),
    "home-aircon-service": ("year", ["6months", "year", "2years"], None),
    "home-hot-water-check": ("year", ["6months", "year", "2years"], None),
    "home-termite-inspection": ("year", ["year", "2years", "3years"], None),
    "home-dryer-vent-clean": ("year", ["3months", "6months", "year", "2years"],
                              "Fire safety groups say clean the vent at least once a year."),
    "home-roof-check": ("year", ["6months", "year", "2years"], None),
    "home-leak-check": ("6months", ["3months", "6months", "year"], None),
    "home-water-meter-test": ("6months", ["3months", "6months", "year"], None),
    "renter-report-problems": ("year", ["3months", "6months", "year"], None),
    "renter-lease-end-check": ("year", ["6months", "year", "2years"], None),
    "renter-contents-insurance": ("year", ["6months", "year", "2years"], None),
    "renter-repairs-list": ("3months", ["month", "3months", "6months"], None),
    "renter-condition-photos": ("year", ["6months", "year", "2years"], None),
    # Registration terms run from 3 months to 2 years depending on the place.
    "car-rego-renewal": ("year", ["3months", "6months", "year", "2years"], None),
    "car-service": ("year", ["3months", "6months", "year"], None),
    "car-tyre-pressure": ("month", ["2weeks", "month", "2months", "3months"],
                          "Tire safety groups say check the pressures monthly."),
    "car-tyre-rotation": ("6months", ["3months", "6months", "year"], None),
    "car-wiper-blades": ("year", ["6months", "year", "2years"], None),
    "car-fluids-check": ("month", ["month", "3months", "6months"], None),
    # Many US policies run for 6 months.
    "car-insurance-renewal": ("year", ["6months", "year", "2years"], None),
    "kids-health-check": ("year", ["6months", "year", "2years"], None),
    "kids-dentist": ("6months", ["3months", "6months", "year"], None),
    "kids-immunisation-check": ("year", ["6months", "year", "2years"], None),
    "kids-school-forms": ("year", ["3months", "6months", "year"], None),
    "kids-emergency-contacts": ("6months", ["3months", "6months", "year"], None),
    "kids-car-seat-check": ("3months", ["month", "3months", "6months"],
                            "Car seat experts say check the fit often, as children grow fast."),
    "kids-clothes-shoes-sizes": ("6months", ["3months", "4months", "6months"], None),
    "pets-worming": ("3months", ["month", "3months", "6months"], None),
    "pets-flea-tick": ("month", ["month", "2months", "3months"], None),
    "pets-vaccinations": ("year", ["year", "2years", "3years"], None),
    "pets-vet-check": ("year", ["6months", "year", "2years"], None),
    "pets-microchip-details": ("year", ["6months", "year", "2years"], None),
    "pets-council-registration": ("year", ["year", "2years", "3years"], None),
    "health-dentist": ("6months", ["3months", "6months", "year", "2years"], None),
    "health-skin-check": ("year", ["6months", "year", "2years"], None),
    "health-eye-test": ("2years", ["year", "2years", "3years", "5years"], None),
    "health-gp-checkup": ("year", ["6months", "year", "2years", "3years"], None),
    # v3: general vaccines reminder. Yearly default kept from the live flu item; no
    # recommendNote, because frequency does not belong in the item text.
    "health-flu-vaccine": ("year", ["year", "2years", "3years"], None),
    "health-prescriptions-check": ("3months", ["month", "2months", "3months", "6months"], None),
    "health-first-aid-kit": ("year", ["6months", "year", "2years"], None),
    # More often suits people who pay estimated tax or want to start early.
    "money-tax-return": ("year", ["3months", "6months", "year"], None),
    "money-insurance-renewals": ("year", ["6months", "year", "2years"], None),
    "money-health-insurance-review": ("year", ["6months", "year", "2years"], None),
    "money-drivers-licence": ("year", ["6months", "year", "2years"], None),
    "money-passport-expiry": ("year", ["year", "2years", "5years"], None),
    "money-subscriptions-review": ("3months", ["month", "3months", "6months", "year"], None),
    "money-super-check": ("year", ["6months", "year", "2years"], None),
    "money-will-review": ("3years", ["year", "2years", "3years", "5years"], None),
    "money-energy-plan-compare": ("year", ["6months", "year", "2years"], None),
    "digital-password-check": ("6months", ["3months", "6months", "year"], None),
    "digital-phone-backup": ("month", ["week", "month", "3months"], None),
    "digital-computer-backup": ("month", ["week", "month", "3months"], None),
    "digital-update-devices": ("month", ["week", "month", "3months"], None),
    "digital-app-permissions": ("6months", ["3months", "6months", "year"], None),
    "digital-account-recovery": ("year", ["6months", "year", "2years"], None),
}

# Tim, 28 Nov 2026: the renter smoke alarm test merges into the home one, which
# shows under both areas. The first area is the item's category.
MERGED = {"renter-smoke-alarm-test": "home-smoke-alarm-test"}
AREAS = {
    "home-smoke-alarm-test": ["home", "renter"],
}

# Spec 15 (Tim, 1 Dec 2026): every job belongs to a topic. The app shows one line per
# topic with its lead job (the first in the picks order). Every job in a topic has the
# same category. Topic id: (display name, [jobs]). Spec 17: names in US English, and
# four ids renamed so the website's addresses read in US English too (tyres, air-con,
# hot-water, contents-insurance). Topic ids are not stored anywhere.
TOPICS = {
    "smoke-alarms": ("Smoke alarms", ["home-smoke-alarm-test", "home-smoke-alarm-expiry"]),
    "safety-switches": ("GFCI and safety switches", ["home-safety-switch-test"]),
    "roof-gutters": ("Roof and gutters", ["home-gutters-clean", "home-roof-check"]),
    "air-conditioning": ("Air conditioning", ["home-aircon-filter-clean", "home-aircon-service"]),
    "water-leaks": ("Water leaks", ["home-leak-check", "home-water-meter-test"]),
    "water-heater": ("Water heater", ["home-hot-water-check"]),
    "termites": ("Termites", ["home-termite-inspection"]),
    "clothes-dryer": ("Clothes dryer", ["home-dryer-vent-clean"]),
    "rental-inspections": ("Inspections and condition", ["renter-inspection-prep", "renter-condition-photos"]),
    "rental-repairs": ("Repairs", ["renter-report-problems", "renter-repairs-list"]),
    "lease": ("Your lease", ["renter-lease-end-check"]),
    "renters-insurance": ("Renters insurance", ["renter-contents-insurance"]),
    "car-registration": ("Car registration", ["car-rego-renewal"]),
    "car-service": ("Car service", ["car-service"]),
    "tires": ("Tires", ["car-tyre-pressure", "car-tyre-rotation"]),
    "car-checks": ("Quick car checks", ["car-fluids-check", "car-wiper-blades"]),
    "car-insurance": ("Car insurance", ["car-insurance-renewal"]),
    "kids-check-ups": ("Kids' checkups", ["kids-health-check", "kids-immunisation-check"]),
    "kids-teeth": ("Kids' teeth", ["kids-dentist"]),
    "school": ("School", ["kids-school-forms", "kids-emergency-contacts"]),
    "car-seats": ("Car seats", ["kids-car-seat-check"]),
    "growing-kids": ("Growing kids", ["kids-clothes-shoes-sizes"]),
    "pet-parasites": ("Worms, fleas and ticks", ["pets-worming", "pets-flea-tick"]),
    "vet-visits": ("Vet visits", ["pets-vet-check", "pets-vaccinations"]),
    "pet-id": ("Microchip and pet license", ["pets-microchip-details", "pets-council-registration"]),
    "dentist": ("Dentist", ["health-dentist"]),
    "skin-checks": ("Skin checks", ["health-skin-check"]),
    "eye-tests": ("Eye exams", ["health-eye-test"]),
    "check-ups": ("Checkups", ["health-gp-checkup"]),
    "medicines": ("Medicines and first aid", ["health-prescriptions-check", "health-first-aid-kit"]),
    "tax": ("Tax return", ["money-tax-return"]),
    "insurance": ("Insurance", ["money-insurance-renewals", "money-health-insurance-review"]),
    "id-documents": ("Driver's license and passport", ["money-drivers-licence", "money-passport-expiry"]),
    "bills": ("Bills and subscriptions", ["money-subscriptions-review", "money-energy-plan-compare"]),
    "retirement": ("Retirement savings", ["money-super-check"]),
    "will": ("Your will", ["money-will-review"]),
    "backups": ("Backups", ["digital-phone-backup", "digital-computer-backup"]),
    "accounts": ("Account security", ["digital-password-check", "digital-account-recovery"]),
    "updates": ("Updates and permissions", ["digital-update-devices", "digital-app-permissions"]),
}

# Spec 17 section A3: each topic's example sources, US first, then others where useful,
# and the "check your local ..." line. Links checked on 2 Dec 2026 against a web search
# index (the build machine could not open them directly); see CONTENT-REVIEW-SPEC17.md.
# Topic id: (where to check locally, [(label, url)]).
SOURCES = {
    "smoke-alarms": ("fire department or fire service", [
        ("U.S. Fire Administration: Smoke alarms", "https://www.usfa.fema.gov/prevention/home-fires/prepare-for-fire/smoke-alarms/"),
        ("NFPA: Installing and maintaining smoke alarms", "https://www.nfpa.org/education-and-research/home-fire-safety/smoke-alarms/installing-and-maintaining-smoke-alarms"),
    ]),
    "safety-switches": ("electrical safety regulator", [
        ("Electrical Safety Foundation: GFCIs", "https://www.esfi.org/ground-fault-circuit-interrupters-gfci/"),
        ("U.S. Consumer Product Safety Commission: GFCI fact sheet", "https://www.cpsc.gov/s3fs-public/099_0.pdf"),
    ]),
    "roof-gutters": ("building or safety authority", [
        ("OSHA: Portable ladder safety", "https://www.osha.gov/sites/default/files/publications/PORTABLE_LADDER_QC.pdf"),
        ("U.S. Consumer Product Safety Commission: Ladder safety", "https://onsafety.cpsc.gov/blog/2011/12/03/ladder-safety-101/"),
    ]),
    "air-conditioning": ("energy agency", [
        ("U.S. Department of Energy: Home cooling", "https://www.energy.gov/sites/default/files/2016/11/f34/HomeCooling101.pdf"),
        ("U.S. Department of Energy: Energy Saver guide", "https://www.energy.gov/sites/default/files/2022-08/energy-saver-guide-2022.pdf"),
    ]),
    "water-leaks": ("water utility", [
        ("EPA WaterSense: Fix a Leak Week", "https://www.epa.gov/watersense/fix-leak-week"),
        ("EPA WaterSense: Home maintenance", "https://www.epa.gov/watersense/home-maintenance"),
    ]),
    "water-heater": ("energy agency or a licensed plumber", [
        ("U.S. Department of Energy: Home energy checklist", "https://www.energy.gov/cmei/femp/home-energy-checklist"),
        ("U.S. Department of Energy: Energy Saver guide", "https://www.energy.gov/sites/default/files/2022-08/energy-saver-guide-2022.pdf"),
    ]),
    "termites": ("pest control licensing authority", [
        ("EPA: Termites, how to identify and control them", "https://www.epa.gov/safepestcontrol/termites-how-identify-and-control-them"),
        ("University of California IPM: Subterranean and other termites", "https://ipm.ucanr.edu/home-and-landscape/subterranean-and-other-termites/"),
        ("National Pesticide Information Center: Termites", "https://npic.orst.edu/pest/termite.html"),
    ]),
    "clothes-dryer": ("fire department or fire service", [
        ("U.S. Fire Administration: Clothes dryer fire safety", "https://www.usfa.fema.gov/downloads/pdf/publications/clothes_dryer_fire_safety_flyer.pdf"),
        ("U.S. Consumer Product Safety Commission: Overheated clothes dryers", "https://www.cpsc.gov/s3fs-public/5022.pdf"),
    ]),
    "rental-inspections": ("tenant rights agency", [
        ("USA.gov: Tenant rights", "https://www.usa.gov/tenant-rights"),
        ("GOV.UK: Guide to the Renters' Rights Act", "https://www.gov.uk/government/publications/guide-to-the-renters-rights-act/guide-to-the-renters-rights-act"),
    ]),
    "rental-repairs": ("tenant rights agency", [
        ("USA.gov: Tenant rights", "https://www.usa.gov/tenant-rights"),
        ("GOV.UK: Making repairs (renting out a property)", "https://www.gov.uk/renting-out-a-property/making-repairs"),
    ]),
    "lease": ("tenant rights agency", [
        ("USA.gov: Tenant rights", "https://www.usa.gov/tenant-rights"),
        ("GOV.UK: Guide to the Renters' Rights Act", "https://www.gov.uk/government/publications/guide-to-the-renters-rights-act/guide-to-the-renters-rights-act"),
    ]),
    "renters-insurance": ("insurance regulator", [
        ("NAIC: Protect your belongings with renters insurance", "https://content.naic.org/article/consumer-insight-renting-your-home-protect-your-belongings-renters-insurance"),
        ("NAIC: Understanding your homeowners or renters policy", "https://content.naic.org/article/consumer-insight-understanding-your-homeowners-or-renters-policy"),
    ]),
    "car-registration": ("motor vehicle agency", [
        ("USA.gov: State motor vehicle services", "https://www.usa.gov/state-motor-vehicle-services"),
        ("GOV.UK: Tax your vehicle", "https://www.gov.uk/vehicle-tax"),
    ]),
    "car-service": ("motor vehicle agency", [
        ("FuelEconomy.gov: Keeping your vehicle in shape", "https://www.fueleconomy.gov/feg/maintain.jsp"),
        ("NHTSA: Check for recalls", "https://www.nhtsa.gov/recalls"),
    ]),
    "tires": ("road safety agency", [
        ("NHTSA: Tire safety", "https://www.nhtsa.gov/vehicle-safety/tires"),
        ("FuelEconomy.gov: Keeping your vehicle in shape", "https://www.fueleconomy.gov/feg/maintain.jsp"),
    ]),
    "car-checks": ("road safety agency", [
        ("FuelEconomy.gov: Keeping your vehicle in shape", "https://www.fueleconomy.gov/feg/maintain.jsp"),
        ("NHTSA: Winter driving tips", "https://www.nhtsa.gov/winter-driving-tips"),
    ]),
    "car-insurance": ("insurance regulator", [
        ("NAIC: Auto insurance", "https://content.naic.org/consumer/auto-insurance.htm"),
        ("NAIC: What does auto insurance cover?", "https://content.naic.org/article/what-you-should-know-about-auto-insurance-coverage"),
    ]),
    "kids-check-ups": ("health service", [
        ("HealthyChildren.org (AAP): Well-child visits", "https://www.healthychildren.org/English/family-life/health-management/Pages/Well-Child-Care-A-Check-Up-for-Success.aspx"),
        ("CDC: Recommended vaccines for young children", "https://www.cdc.gov/vaccines/imz-schedules/child-easyread.html"),
    ]),
    "kids-teeth": ("health service", [
        ("MouthHealthy (ADA): Your baby's first dental visit", "https://www.mouthhealthy.org/life-stages/babies-and-kids/first-dental-visit-for-baby"),
        ("American Academy of Pediatric Dentistry: Parent FAQ", "https://www.aapd.org/resources/parent/faq/"),
    ]),
    "school": ("school or emergency management office", [
        ("Ready.gov: Family communication plan", "https://www.ready.gov/sites/default/files/2020-03/ready_family-communications-plan_parents.pdf"),
        ("American Red Cross: Plan how to reach loved ones", "https://www.redcross.org/about-us/news-and-events/news/2021/disasters-plan-on-how-to-get-in-touch-with-loved-ones.html"),
    ]),
    "car-seats": ("road safety agency", [
        ("NHTSA: Car seats and booster seats", "https://www.nhtsa.gov/vehicle-safety/car-seats-and-booster-seats"),
        ("HealthyChildren.org (AAP): Car seats", "https://www.healthychildren.org/English/safety-prevention/on-the-go/Pages/Car-Safety-Seats-Information-for-Families.aspx"),
    ]),
    "growing-kids": ("health service", [
        ("American Podiatric Medical Association: Buying children's footwear", "https://www.apma.org/patients-and-the-public/tips-for-healthy-feet/buying-childrens-footwear/"),
        ("HealthyChildren.org (AAP): Shoes for active toddlers", "https://www.healthychildren.org/English/ages-stages/toddler/Pages/Shoes-for-Active-Toddlers.aspx"),
    ]),
    "pet-parasites": ("vet", [
        ("Companion Animal Parasite Council: FAQs", "https://www.petsandparasites.org/resources/faqs"),
        ("AVMA: External parasites", "https://www.avma.org/resources-tools/pet-owners/petcare/external-parasites"),
    ]),
    "vet-visits": ("vet", [
        ("AAHA: Preventive healthcare for pets", "https://www.aaha.org/resources/preventive-healthcare-for-pets/"),
        ("AVMA: Heartworm disease", "https://www.avma.org/resources-tools/pet-owners/petcare/heartworm-disease"),
    ]),
    "pet-id": ("animal services", [
        ("AVMA: Microchipping FAQs", "https://www.avma.org/resources-tools/pet-owners/petcare/microchips-reunite-pets-families/microchipping-faq"),
        ("AAHA: Pet microchipping FAQs", "https://www.aaha.org/resources/pet-microchipping-faqs/"),
    ]),
    "dentist": ("health service", [
        ("MouthHealthy (ADA): Going to the dentist", "https://www.mouthhealthy.org/dental-care/questions-about-going-to-the-dentist/"),
        ("CDC: Oral health tips for adults", "https://www.cdc.gov/oral-health/prevention/oral-health-tips-for-adults.html"),
        ("NHS (UK): Dental checkups", "https://www.nhs.uk/live-well/healthy-teeth-and-gums/dental-check-ups/"),
    ]),
    "skin-checks": ("health service", [
        ("American Academy of Dermatology: How to check your skin", "https://www.aad.org/public/diseases/skin-cancer/check-skin"),
        ("American Cancer Society: Skin self-exams", "https://www.cancer.org/cancer/risk-prevention/sun-and-uv/skin-exams.html"),
    ]),
    "eye-tests": ("health service", [
        ("American Academy of Ophthalmology: Eye exam basics", "https://www.aao.org/eye-health/tips-prevention/eye-exams-101"),
        ("NHS (UK): How often to have an eye test", "https://www.nhs.uk/nhs-services/opticians/how-often-can-i-have-a-free-nhs-eye-test/"),
    ]),
    "check-ups": ("health service", [
        ("MyHealthfinder: Preventive care for you", "https://odphp.health.gov/myhealthfinder"),
        ("MyHealthfinder: Get screened", "https://odphp.health.gov/myhealthfinder/doctor-visits/screening-tests/get-screened"),
    ]),
    "medicines": ("pharmacy or health service", [
        ("FDA: Disposing of unused medicines", "https://www.fda.gov/consumers/consumer-updates/where-and-how-dispose-unused-medicines"),
        ("American Red Cross: Make a first aid kit", "https://www.redcross.org/get-help/how-to-prepare-for-emergencies/anatomy-of-a-first-aid-kit.html"),
    ]),
    "tax": ("tax authority", [
        ("IRS: When to file", "https://www.irs.gov/filing/individuals/when-to-file"),
        ("IRS: Get ready to file your taxes", "https://www.irs.gov/individuals/get-ready-to-file-your-taxes"),
    ]),
    "insurance": ("insurance regulator", [
        ("NAIC: How does insurance work?", "https://content.naic.org/consumer/how-does-insurance-work"),
        ("HealthCare.gov: Compare plans every year", "https://www.healthcare.gov/comparing-plans-to-re-enroll/"),
    ]),
    "id-documents": ("motor vehicle agency or passport office", [
        ("U.S. State Department: Passports", "https://travel.state.gov/en/passports.html"),
        ("USA.gov: State motor vehicle services", "https://www.usa.gov/state-motor-vehicle-services"),
        ("GOV.UK: Driving and transport", "https://www.gov.uk/browse/driving"),
    ]),
    "bills": ("consumer protection agency", [
        ("CFPB: How do I stop automatic payments from my bank account?", "https://www.consumerfinance.gov/ask-cfpb/how-do-i-stop-automatic-payments-from-my-bank-account-en-2023/"),
        ("Energy Made Easy (Australia): Compare energy plans", "https://www.energymadeeasy.gov.au/"),
    ]),
    "retirement": ("retirement savings regulator", [
        ("U.S. Department of Labor: A look at 401(k) plan fees", "https://www.dol.gov/sites/dolgov/files/ebsa/about-ebsa/our-activities/resource-center/publications/401k-plan-fees.pdf"),
        ("U.S. Department of Labor: Retirement Savings Lost and Found", "https://lostandfound.dol.gov/"),
    ]),
    "will": ("legal aid service or a lawyer", [
        ("National Institute on Aging: Getting your affairs in order checklist", "https://www.nia.nih.gov/health/advance-care-planning/getting-your-affairs-order-checklist-documents-prepare-future"),
        ("Moneysmart (Australia): Wills and powers of attorney", "https://moneysmart.gov.au/plan-for-your-retirement/wills-and-powers-of-attorney"),
    ]),
    "backups": ("cyber security agency", [
        ("CISA: Individuals and families", "https://www.cisa.gov/audiences/individuals-and-families"),
        ("NCSC (UK): Back up your most important data", "https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online/always-back-up-your-most-important-data"),
    ]),
    "accounts": ("cyber security agency", [
        ("CISA: Secure yourself and your family", "https://www.cisa.gov/secure-our-world/secure-yourself-your-family"),
        ("NCSC (UK): Top tips for staying secure online", "https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online"),
    ]),
    "updates": ("cyber security agency", [
        ("CISA: Secure Our World", "https://www.cisa.gov/secure-our-world"),
        ("NCSC (UK): Top tips for staying secure online", "https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online"),
    ]),
}
# Links not found at that exact address in the search index (flagged in the review table):
# an organisation home page where no page turned up, and a collection page whose sub-page
# was found.
UNCHECKED_SOURCES = {
    "https://www.ncsc.gov.uk/collection/top-tips-for-staying-secure-online",
}


# Launch prep, 3 Dec 2026: topics whose every source answered ok (200 after redirects) in
# the Source links run on GitHub Actions (run 47015022897). A topic with any link that was
# blocked or flaky there (403, a bot check, a timeout) has no date, so its page shows no
# "Last checked" line. Rerun .github/workflows/source-links.yml before changing a date.
SOURCES_CHECKED_ON = "2026-12-03"
SOURCES_CHECKED = {
    "smoke-alarms", "air-conditioning", "water-leaks", "water-heater", "termites", "clothes-dryer",
    "rental-inspections", "rental-repairs", "lease", "car-registration", "kids-teeth", "school",
    "growing-kids", "pet-parasites", "skin-checks", "eye-tests", "check-ups", "tax", "bills",
    "backups", "accounts", "updates",
}


def sources_note(where):
    """Spec 17 section A3: the one line under a topic's sources."""
    return "Advice varies by place; check your local " + where + "."


# Spec 15: items whose shared title, why, interval or regions changed from catalogue v1
# (version 2). New jobs start at version 1. No id changed.
VERSION_2 = {
    "home-smoke-alarm-test", "home-smoke-alarm-expiry", "home-safety-switch-test", "home-gutters-clean",
    "home-aircon-filter-clean", "home-aircon-service", "home-hot-water-check", "home-termite-inspection",
    "home-dryer-vent-clean", "home-roof-check", "renter-inspection-prep", "renter-lease-end-check",
    "renter-repairs-list", "renter-condition-photos", "car-rego-renewal", "car-service", "car-tyre-rotation",
    "car-fluids-check", "kids-health-check", "kids-immunisation-check", "kids-school-forms",
    "kids-car-seat-check", "pets-flea-tick", "pets-microchip-details", "pets-council-registration",
    "health-skin-check", "health-gp-checkup", "health-flu-vaccine", "health-prescriptions-check",
    "money-tax-return", "money-drivers-licence", "money-super-check", "money-energy-plan-compare",
    # After QA (1 Dec 2026): neutral words for "tyre" and "trustee service".
    "car-tyre-pressure", "money-will-review",
}
# Tim, 1 Dec 2026 (after the QA re-test): items whose content changed again from the
# version 2 asset (tyre titles restored, roof why tightened with neutral words).
VERSION_3 = {"car-tyre-pressure", "car-tyre-rotation", "home-roof-check"}
NEW_IN_V2 = {"home-leak-check", "home-water-meter-test", "renter-report-problems"}
# Spec 17: items whose title or why changed in the US English pass. Each goes up one
# version from the version it had in catalogue 2.
SPEC17_CHANGED = {
    "car-service", "car-tyre-pressure", "car-tyre-rotation", "car-wiper-blades", "health-dentist",
    "health-eye-test", "health-first-aid-kit", "health-gp-checkup", "home-aircon-filter-clean",
    "home-aircon-service", "home-gutters-clean", "home-hot-water-check", "home-leak-check",
    "home-roof-check", "home-safety-switch-test", "home-smoke-alarm-expiry",
    "home-smoke-alarm-test", "home-termite-inspection", "home-water-meter-test", "kids-dentist",
    "kids-emergency-contacts", "kids-health-check", "kids-immunisation-check", "kids-school-forms",
    "money-drivers-licence", "money-passport-expiry", "money-super-check",
    "pets-council-registration", "pets-vet-check", "pets-worming", "renter-condition-photos",
    "renter-contents-insurance", "renter-repairs-list", "renter-report-problems",
}


# 3 Dec 2026 (Tim): global phrasing where a US-only term would not be understood
# elsewhere. 4 Dec 2026: those parentheticals (RCD, mould, reticulation, and the
# like) came off titles and other customer-facing text; keywords still keep them.
GLOBAL_NAMES_CHANGED = {
    "home-safety-switch-test",
    "home-hot-water-check",
    "home-leak-check",
    "home-water-meter-test",
    "renter-contents-insurance",
    "health-eye-test",
    "health-prescriptions-check",
}

# Spec 22: the topics that had no sources. Their links were opened on 2026-12-16.
SPEC22_CHECKED = {
    "garden-irrigation", "outdoor-and-structure", "garage-and-access", "home-inventory",
    "mold-damp", "general-pest", "pool-safety", "security", "solar", "evaporative-cooling",
    "carpet-and-windows", "house-cleaning", "lawn-care", "renter-sums-insured", "rental-admin",
    "car-filters", "car-other-service", "car-battery-brakes", "kids-online", "kids-health-checks",
    "kids-safety-gear", "kids-care-admin", "kids-activities", "child-restraints-expiry",
    "kids-allergy-asthma", "pet-dental", "pet-heartworm", "pet-care", "pet-insurance", "hearing",
    "heart-health", "loans-savings", "insurance-beneficiaries", "insurance-cover", "legal-documents",
    "retirement-contributions", "retirement-beneficiaries", "data-breaches", "privacy-settings",
    "account-renewals", "device-lifecycle",
}

# v3: the live flu item becomes a general vaccines reminder.
SYSD_V3_CHANGED = {
    "health-flu-vaccine",
}

# Spec 11b (Tim, 3 Dec 2026): the rental inspection becomes a one-off date job.
SPEC11B_CHANGED = {
    "renter-inspection-prep",
}

# 4 Dec 2026: drop Australian/British terms from titles, why text and topic names
# (plain US/global wording). Item ids stay the same.
US_PLAIN_CHANGED = {
    "home-safety-switch-test",
    "home-hot-water-check",
    "home-leak-check",
    "home-water-meter-test",
    "renter-contents-insurance",
    "health-eye-test",
    "health-prescriptions-check",
    "money-super-check",
    "home-bore-pump",
    "home-downpipes",
    "home-mould-check",
    "home-retic-battery",
    "home-retic-service",
    "home-irrigation-winterize",
    "renter-contents-sum",
    "kids-holiday-care",
    "money-contents-sum",
    "money-loan-review",
    "money-salary-sacrifice",
    "money-retirement-beneficiaries",
}

# Tim, 16 Dec 2026: these two defaults go back to the interval they had before
# they were set to monthly. Choices stay. Each item's version goes up by one.
DEFAULTS_16DEC = {
    "home-garage-door",
    "home-security-system",
}


def item_version(item_id):
    before = 3 if item_id in VERSION_3 else 2 if item_id in VERSION_2 else 1
    v = before + 1 if item_id in SPEC17_CHANGED else before
    v = v + 1 if item_id in GLOBAL_NAMES_CHANGED else v
    v = v + 1 if item_id in SYSD_V3_CHANGED else v
    v = v + 1 if item_id in SPEC11B_CHANGED else v
    v = v + 1 if item_id in US_PLAIN_CHANGED else v
    # Spec 20 (Tim, 16 Dec 2026): every item's why was reviewed and changed.
    v = v + 1
    # Tim, 16 Dec 2026: these two defaults changed again the same day.
    return v + 1 if item_id in DEFAULTS_16DEC else v


def check_one_off(item):
    """Spec 11b section E: a one-off has a date, no repeat and no frequency fields."""
    item_id = item["id"]
    if not item.get("needsDate"):
        sys.exit(f"{item_id}: a one-off needs needsDate")
    for key in ("every", "choices", "interval", "recommendNote"):
        if key in item:
            sys.exit(f"{item_id}: a one-off has no {key}")
    if item_id in FREQUENCY:
        sys.exit(f"{item_id}: a one-off is in FREQUENCY")
    days_before = item.get("remindDaysBefore", 0)
    if not isinstance(days_before, int) or isinstance(days_before, bool) or not 0 <= days_before <= 365:
        sys.exit(f"{item_id}: bad remindDaysBefore {days_before!r}")
    return days_before


# Spec 15: shared words must be true anywhere. These never appear in a title, why,
# recommendNote, topic name or source label (whole words; the short forms are
# case-sensitive). Keywords may still use these as search aliases (they are never shown).
BANNED_WORDS = [
    "rego", "medicare", "centrelink", "superannuation", "bushfire", "bond", "lodge",
    "council", "logbook", "australia", "australian", "your state", "state's",
    "new south wales", "victoria", "victorian", "queensland", "western australia", "south australia",
    "tasmania", "tasmanian", "northern territory", "australian capital territory",
    "child health nurse", "trustee service",
    # Spec 17: customer-facing text is US English.
    "tyre", "tyres", "colour", "colours", "licence", "licences", "storey", "storeys", "windscreen",
    "torch", "immunisation", "immunisations", "enrolment", "organise", "organised", "air-con", "aircon",
    "check-up", "check-ups",
    # 4 Dec 2026: leftover Australian/British terms also stay out of customer-facing text.
    "mould", "reticulation", "downpipe", "downpipes", "super", "sum insured", "sums insured",
    "home loan", "sight test",
    # 5 Dec 2026: cross-reference notes name the other job plainly; "already in Do" and
    # "Do already has" read like internal notes on the website and in the app.
    "already in do", "do already has",
]
BANNED_EXACT = ["ATO", "GP", "CTP", "NSW", "VIC", "Vic", "QLD", "Qld", "WA", "SA", "TAS", "Tas", "ACT", "NT", "RCD", "RCDs"]
# Spec 17: never print an emergency number; say "call emergency services".
EMERGENCY_NUMBER = re.compile(r"(?<![\d$,.])(911|000|999|112|111|triple zero)(?![\d,])", re.IGNORECASE)
# Spec 17: no "Using WA rules" style line anywhere.
USING_RULES = re.compile(r"\busing\b.*\brules\b", re.IGNORECASE)


# Organisation names in source labels may use their own words ("Parasite Council"), so
# labels are checked only for these, emergency numbers and "Using ... rules".
LABEL_BANNED = ["rego", "tyre", "tyres", "colour", "colours", "licence", "licences",
                "mould", "reticulation", "downpipe", "downpipes"]


def banned_in(text, words=None):
    lower = text.lower()
    exact = BANNED_EXACT if words is None else []
    words = BANNED_WORDS if words is None else words
    hits = [w for w in words if re.search(r"(?<![a-z])" + re.escape(w) + r"(?![a-z])", lower)]
    hits += [w for w in exact if re.search(r"(?<![A-Za-z])" + re.escape(w) + r"(?![A-Za-z])", text)]
    if EMERGENCY_NUMBER.search(text):
        hits.append("emergency number")
    if USING_RULES.search(text):
        hits.append("Using ... rules")
    if re.search(r"[\u2013\u2014]", text):
        hits.append("dash")
    return hits


def sentences_of(text):
    """Sentences, counting a trailing fragment with no stop as one."""
    return [part.strip() for part in re.findall(r"[^.!?]+[.!?]+|[^.!?]+$", text.strip()) if part.strip()]


# Spec 20: why answers what goes wrong, or what you get. It is not a step, a note
# to us, or a citation. Health items still name a professional.
WHY_LIMIT = 220
HEALTH_PROFESSIONAL = re.compile(r"doctor|dentist|optometrist|pharmac|nurse", re.IGNORECASE)
WHY_DO = re.compile(r"(?<![A-Za-z])Do(?![A-Za-z])")
WHY_BANNED = re.compile(r"(?<![A-Za-z])(reminder|separate)(?![A-Za-z])", re.IGNORECASE)


def source_name_hits(why, labels):
    """The organisation named on a source label must not appear in why."""
    hits = []
    for label in labels:
        name = label.split(":", 1)[0].strip()
        if len(name) < 3:
            continue
        if " " in name:
            if name.lower() in why.lower():
                hits.append(name)
        elif re.search(r"(?<![A-Za-z])" + re.escape(name) + r"(?![A-Za-z])", why):
            hits.append(name)
    return hits


def check_why(item_id, why, health, labels):
    """Spec 20 section 3: the checks the converter can make."""
    if not isinstance(why, str) or not why.strip():
        sys.exit(f"{item_id}: why is empty")
    why = why.strip()
    problems = []
    count = len(sentences_of(why))
    if count > 2:
        problems.append(f"{count} sentences")
    if len(why) > WHY_LIMIT:
        problems.append(f"{len(why)} characters")
    if WHY_DO.search(why):
        problems.append('names Do')
    banned = WHY_BANNED.findall(why)
    if banned:
        problems.append("has " + ", ".join(sorted(set(w.lower() for w in banned))))
    names = source_name_hits(why, labels)
    if names:
        problems.append("names a source: " + ", ".join(names))
    if health and not HEALTH_PROFESSIONAL.search(why):
        problems.append("a health item must name a professional")
    if problems:
        sys.exit(f"{item_id}: why {'; '.join(problems)}: {why}")
    return why


def optional_copy(item_id, how, safety):
    """Spec 20: how is at most three sentences; safety is one step per string."""
    if how is not None:
        if not isinstance(how, str) or not how.strip():
            sys.exit(f"{item_id}: how must be a sentence or left out")
        how = how.strip()
        if len(sentences_of(how)) > 3:
            sys.exit(f"{item_id}: how has more than three sentences")
        hits = banned_in(how)
        if hits:
            sys.exit(f"{item_id}: how has {hits}")
    else:
        how = None
    if safety is None:
        safety = []
    if not isinstance(safety, list) or any(not isinstance(step, str) or not step.strip() for step in safety):
        sys.exit(f"{item_id}: safety must be a list of steps")
    safety = [step.strip() for step in safety]
    for step in safety:
        hits = banned_in(step)
        if hits:
            sys.exit(f"{item_id}: safety has {hits}: {step}")
    return how, safety

# 0 to 100. High-confidence, common items higher; low-confidence items lower.
PRIORITY = {
    "home-smoke-alarm-test": 95,
    "home-smoke-alarm-expiry": 80,
    "home-safety-switch-test": 88,
    "home-gutters-clean": 64,
    "home-aircon-filter-clean": 60,
    "home-aircon-service": 52,
    "home-hot-water-check": 40,
    "home-termite-inspection": 72,
    "home-dryer-vent-clean": 34,
    "home-roof-check": 36,
    # Spec 15 (Tim, 1 Dec 2026): new jobs, medium confidence, mid-table until sourced.
    "home-leak-check": 56,
    "home-water-meter-test": 49,
    "renter-report-problems": 50,
    "renter-inspection-prep": 44,
    "renter-lease-end-check": 70,
    "renter-contents-insurance": 58,
    "renter-repairs-list": 42,
    "renter-condition-photos": 38,
    "car-rego-renewal": 93,
    "car-service": 78,
    "car-tyre-pressure": 84,
    "car-tyre-rotation": 58,
    "car-wiper-blades": 50,
    "car-fluids-check": 56,
    "car-insurance-renewal": 66,
    "kids-health-check": 46,
    "kids-dentist": 74,
    "kids-immunisation-check": 45,
    "kids-school-forms": 48,
    "kids-emergency-contacts": 41,
    "kids-car-seat-check": 47,
    "kids-clothes-shoes-sizes": 35,
    "pets-worming": 68,
    "pets-flea-tick": 67,
    "pets-vaccinations": 63,
    "pets-vet-check": 85,
    "pets-microchip-details": 54,
    "pets-council-registration": 60,
    "health-dentist": 89,
    "health-skin-check": 45,
    "health-eye-test": 43,
    "health-gp-checkup": 65,
    "health-flu-vaccine": 86,
    "health-prescriptions-check": 39,
    "health-first-aid-kit": 52,
    "money-tax-return": 91,
    "money-insurance-renewals": 57,
    "money-health-insurance-review": 59,
    "money-drivers-licence": 62,
    "money-passport-expiry": 64,
    "money-subscriptions-review": 63,
    "money-super-check": 61,
    "money-will-review": 37,
    "money-energy-plan-compare": 55,
    "digital-password-check": 44,
    "digital-phone-backup": 76,
    "digital-computer-backup": 62,
    "digital-update-devices": 66,
    "digital-app-permissions": 36,
    "digital-account-recovery": 42,
}

# Up to three related items each, best first. Every id must exist.
RELATED = {
    "home-smoke-alarm-test": ["home-smoke-alarm-expiry", "home-safety-switch-test"],
    "home-smoke-alarm-expiry": ["home-smoke-alarm-test"],
    "home-safety-switch-test": ["home-smoke-alarm-test"],
    "home-gutters-clean": ["home-roof-check"],
    "home-aircon-filter-clean": ["home-aircon-service"],
    "home-aircon-service": ["home-aircon-filter-clean"],
    "home-hot-water-check": ["home-safety-switch-test"],
    "home-termite-inspection": ["home-roof-check"],
    "home-dryer-vent-clean": ["home-aircon-filter-clean"],
    "home-roof-check": ["home-gutters-clean"],
    "home-leak-check": ["home-water-meter-test", "home-hot-water-check"],
    "home-water-meter-test": ["home-leak-check"],
    "renter-report-problems": ["renter-repairs-list", "renter-inspection-prep"],
    "renter-inspection-prep": ["renter-repairs-list", "renter-condition-photos"],
    "renter-lease-end-check": ["renter-condition-photos", "renter-contents-insurance"],
    "renter-contents-insurance": ["money-insurance-renewals"],
    "renter-repairs-list": ["renter-inspection-prep"],
    "renter-condition-photos": ["renter-lease-end-check"],
    "car-rego-renewal": ["car-insurance-renewal", "money-drivers-licence"],
    "car-service": ["car-tyre-rotation", "car-rego-renewal"],
    "car-tyre-pressure": ["car-tyre-rotation", "car-fluids-check"],
    "car-tyre-rotation": ["car-tyre-pressure"],
    "car-wiper-blades": ["car-fluids-check"],
    "car-fluids-check": ["car-tyre-pressure", "car-wiper-blades"],
    "car-insurance-renewal": ["car-rego-renewal"],
    "kids-health-check": ["kids-immunisation-check", "kids-dentist"],
    "kids-dentist": ["kids-health-check"],
    "kids-immunisation-check": ["kids-health-check"],
    "kids-school-forms": ["kids-emergency-contacts"],
    "kids-emergency-contacts": ["kids-school-forms"],
    "kids-car-seat-check": ["kids-clothes-shoes-sizes"],
    "kids-clothes-shoes-sizes": ["kids-car-seat-check"],
    "pets-worming": ["pets-flea-tick"],
    "pets-flea-tick": ["pets-worming"],
    "pets-vaccinations": ["pets-vet-check"],
    "pets-vet-check": ["pets-vaccinations", "pets-worming"],
    "pets-microchip-details": ["pets-council-registration"],
    "pets-council-registration": ["pets-microchip-details"],
    "health-dentist": ["health-gp-checkup"],
    "health-skin-check": ["health-gp-checkup"],
    "health-eye-test": ["health-gp-checkup"],
    "health-gp-checkup": ["health-prescriptions-check", "health-skin-check"],
    "health-flu-vaccine": ["health-gp-checkup", "health-tetanus", "health-vaccination-record"],
    "health-prescriptions-check": ["health-first-aid-kit"],
    "health-first-aid-kit": ["health-prescriptions-check"],
    "money-tax-return": ["money-super-check"],
    "money-insurance-renewals": ["money-health-insurance-review"],
    "money-health-insurance-review": ["money-insurance-renewals"],
    "money-drivers-licence": ["money-passport-expiry"],
    "money-passport-expiry": ["money-drivers-licence"],
    "money-subscriptions-review": ["money-energy-plan-compare"],
    "money-super-check": ["money-tax-return"],
    "money-will-review": ["money-super-check"],
    "money-energy-plan-compare": ["money-subscriptions-review"],
    "digital-password-check": ["digital-account-recovery"],
    "digital-phone-backup": ["digital-computer-backup"],
    "digital-computer-backup": ["digital-phone-backup"],
    "digital-update-devices": ["digital-app-permissions"],
    "digital-app-permissions": ["digital-password-check"],
    "digital-account-recovery": ["digital-password-check"],
}

# Lower case phrases matched against what someone types in Add. Spec 17: US words first;
# other spellings stay as extra matches (keywords are never shown). Never "rego".
KEYWORDS = {
    "home-smoke-alarm-test": ["smoke alarm", "smoke detector", "fire alarm", "smoke alarm rental"],
    "home-smoke-alarm-expiry": ["smoke alarm expiration", "replace smoke alarm", "smoke alarm expiry"],
    "home-safety-switch-test": ["gfci", "gfci outlet", "safety switch", "electrical safety switch", "rcd", "rcbo", "circuit breaker"],
    "home-gutters-clean": ["clean the gutters", "gutters"],
    "home-aircon-filter-clean": ["ac filter", "hvac filter", "furnace filter", "air conditioner filter", "aircon filter", "air-con filter"],
    "home-aircon-service": ["ac service", "hvac service", "air conditioner service", "aircon service", "air-con service"],
    "home-hot-water-check": ["water heater", "hot water heater", "hot water", "hot water system"],
    "home-termite-inspection": ["termite", "termites", "pest inspection"],
    "home-dryer-vent-clean": ["dryer vent", "dryer duct", "dryer lint"],
    "home-roof-check": ["roof check", "roof shingles", "roof tiles", "roof leak", "attic"],
    "home-leak-check": ["water leak", "leaking faucet", "dripping faucet", "leaking tap", "dripping tap", "leak check"],
    "home-water-meter-test": ["water meter", "meter reading", "leak test"],
    "renter-report-problems": ["report a leak", "tell the landlord", "landlord repairs", "maintenance request"],
    "renter-inspection-prep": ["rental inspection", "routine inspection", "house inspection"],
    "renter-lease-end-check": ["lease ends", "end of lease", "lease renewal"],
    "renter-contents-insurance": ["renters insurance", "renter's insurance", "contents insurance"],
    "renter-repairs-list": ["repairs list", "rental repairs", "property manager"],
    "renter-condition-photos": ["move-in photos", "security deposit", "condition report", "rental photos"],
    "car-rego-renewal": ["car registration", "vehicle registration", "registration renewal", "dmv", "license plate"],
    "car-service": ["car service", "service the car", "car maintenance", "oil change service"],
    "car-tyre-pressure": ["tire pressure", "tires", "tyre pressure", "tyres"],
    "car-tyre-rotation": ["tire rotation", "rotate tires", "tire tread", "tyre rotation", "rotate tyres", "tyre tread"],
    "car-wiper-blades": ["wipers", "wiper blades", "windshield wipers"],
    "car-fluids-check": ["engine oil", "oil change", "coolant", "washer fluid"],
    "car-insurance-renewal": ["car insurance"],
    "kids-health-check": ["kids checkup", "well-child visit", "kids health check", "child health check"],
    "kids-dentist": ["kids dentist", "kids dental", "pediatric dentist"],
    "kids-immunisation-check": ["kids vaccinations", "kids shots", "immunization", "immunizations", "immunisation", "immunisations"],
    "kids-school-forms": ["school forms", "permission slip", "enrollment forms", "enrolment forms"],
    "kids-emergency-contacts": ["emergency contacts"],
    "kids-car-seat-check": ["car seat", "booster seat"],
    "kids-clothes-shoes-sizes": ["shoe size", "school shoes", "clothes sizes"],
    "pets-worming": ["deworming", "deworm the dog", "deworm the cat", "worming", "worm the dog", "worm the cat", "heartworm"],
    "pets-flea-tick": ["flea treatment", "flea and tick", "tick treatment", "fleas"],
    "pets-vaccinations": ["pet vaccination", "dog vaccination", "cat vaccination"],
    "pets-vet-check": ["vet check", "vet appointment", "the vet"],
    "pets-microchip-details": ["microchip"],
    "pets-council-registration": ["pet license", "dog license", "pet registration", "dog registration", "cat registration"],
    "health-dentist": ["dentist", "dental"],
    "health-skin-check": ["skin check"],
    "health-eye-test": ["eye exam", "eye test", "sight test", "eye doctor", "optometrist", "new glasses"],
    "health-gp-checkup": ["physical", "annual physical", "doctor appointment", "checkup", "health check-up", "gp appointment"],
    "health-flu-vaccine": ["flu shot", "flu vaccine", "flu jab", "vaccines due", "covid vaccine", "immunization check"],
    "health-prescriptions-check": ["prescription", "prescriptions", "refill", "refills", "repeats", "repeat script"],
    "health-first-aid-kit": ["first aid", "first aid kit"],
    "money-tax-return": ["tax return", "file taxes", "do my taxes", "lodge tax"],
    "money-insurance-renewals": ["insurance renewal", "home insurance", "insurance renewals"],
    "money-health-insurance-review": ["health insurance", "open enrollment", "private health"],
    "money-drivers-licence": ["driver's license", "drivers license", "license renewal", "drivers licence", "driver's licence", "licence renewal"],
    "money-passport-expiry": ["passport"],
    "money-subscriptions-review": ["subscriptions", "streaming subscriptions", "cancel subscription"],
    "money-super-check": ["retirement savings", "401k", "401(k)", "ira", "pension fund", "superannuation", "super fund", "super balance"],
    "money-will-review": ["make a will", "update my will", "review my will", "update the will"],
    "money-energy-plan-compare": ["energy plan", "electricity plan", "electricity bill", "power bill", "utility bill"],
    "digital-password-check": ["passwords", "password manager", "change passwords"],
    "digital-phone-backup": ["phone backup", "back up phone"],
    "digital-computer-backup": ["computer backup", "back up computer", "laptop backup"],
    "digital-update-devices": ["software update", "update devices"],
    "digital-app-permissions": ["app permissions"],
    "digital-account-recovery": ["account recovery", "two-factor", "2fa"],
}


def load_frequencies(doc):
    """Spec 17 section C: checks frequencies.json and returns {key: (index, every, unit)}.

    Fails unless the file is format 1, indexes run 0, 1, 2 ... with no gaps, keys are
    unique, every unit is WEEK, MONTH or YEAR, there are at most 128 entries (7 bits in a
    list code), and the first twelve are exactly the spec's table (append-only).
    """
    rows = doc.get("frequencies")
    if doc.get("format") != 1 or not isinstance(rows, list):
        sys.exit("frequencies.json: expected format 1 with a frequencies list")
    if len(rows) > 128:
        sys.exit("frequencies.json: more than 128 entries do not fit 7 bits")
    table = {}
    for position, row in enumerate(rows):
        key, index = row.get("key"), row.get("index")
        if index != position:
            sys.exit(f"frequencies.json: entry {position} has index {index!r}")
        if not isinstance(key, str) or not re.fullmatch(r"[0-9a-z]+", key) or key in table:
            sys.exit(f"frequencies.json: bad or repeated key {key!r}")
        every, unit = row.get("every"), row.get("unit")
        if not isinstance(every, int) or isinstance(every, bool) or not 1 <= every <= 99 or unit not in UNIT_DAYS:
            sys.exit(f"frequencies.json: bad interval for {key}")
        if not isinstance(row.get("label"), str) or not row["label"].startswith("Every "):
            sys.exit(f"frequencies.json: bad label for {key}")
        table[key] = (index, every, unit)
    if list(table)[:len(SPEC_FREQUENCIES)] != SPEC_FREQUENCIES:
        sys.exit("frequencies.json: the first entries must be the Spec 17 table, unchanged")
    return table


def days(table, key):
    _, every, unit = table[key]
    return every * UNIT_DAYS[unit]


def load_expansion_topics():
    """Topics and sources for SYSD v3 expansion items. Missing file means none."""
    if not EXPANSION_TOPICS.is_file():
        return {}
    rows = json.loads(EXPANSION_TOPICS.read_text(encoding="utf-8"))
    if not isinstance(rows, list):
        sys.exit("sysd-expansion-topics.json: expected a list of topics")
    out = {}
    for topic in rows:
        topic_id = topic.get("id")
        if not isinstance(topic_id, str) or not topic_id or topic_id in out:
            sys.exit(f"sysd-expansion-topics.json: bad or repeated id {topic_id!r}")
        if not isinstance(topic.get("name"), str) or not topic["name"].strip():
            sys.exit(f"topic {topic_id}: no name")
        out[topic_id] = topic
    return out


def check_frequency(item_id, every, choices, note, frequencies):
    """Spec 17 section A5: the default is among 3 to 5 known choices, most often first."""
    for key in [every] + list(choices):
        if key not in frequencies:
            sys.exit(f"{item_id}: {key} is not in frequencies.json")
    if every not in choices:
        sys.exit(f"{item_id}: the default {every} is not among its choices")
    if not 3 <= len(choices) <= 5:
        sys.exit(f"{item_id}: {len(choices)} choices, expected 3 to 5")
    spans = [days(frequencies, key) for key in choices]
    if any(a >= b for a, b in zip(spans, spans[1:])):
        sys.exit(f"{item_id}: choices must run from most to least often, no repeats")
    if note is not None and (not note.strip() or len(note) > 90):
        sys.exit(f"{item_id}: a recommendNote must be one short line")
    return every, list(choices), note


def frequency_for(item, frequencies):
    item_id = item["id"]
    if "every" in item or "choices" in item:
        if "every" not in item or "choices" not in item:
            sys.exit(f"{item_id}: every and choices must be provided together")
        return check_frequency(item_id, item["every"], item["choices"], item.get("recommendNote"), frequencies)
    if item_id not in FREQUENCY:
        sys.exit(f"{item_id}: no every and choices")
    every, choices, note = FREQUENCY[item_id]
    return check_frequency(item_id, every, choices, note, frequencies)


def check_sources(topic_id):
    """Spec 17 section A3 and A5: 1 to 3 https links with a label, and a local line."""
    if topic_id not in SOURCES:
        sys.exit(f"topic {topic_id} has no sources")
    where, links = SOURCES[topic_id]
    if not 1 <= len(links) <= 3:
        sys.exit(f"topic {topic_id}: {len(links)} sources, expected 1 to 3")
    for label, url in links:
        if not label.strip() or not re.fullmatch(r"https://[a-z0-9.-]+\.[a-z]{2,}/\S*", url):
            sys.exit(f"topic {topic_id}: bad source {label!r} {url!r}")
        hits = banned_in(label, LABEL_BANNED)
        if hits:
            sys.exit(f"topic {topic_id}: source label {label!r} has {hits}")
    note = sources_note(where)
    hits = banned_in(note)
    if hits:
        sys.exit(f"topic {topic_id}: sources note has {hits}")
    out = {"sources": [{"label": label, "url": url} for label, url in links], "sourcesNote": note}
    if topic_id in SOURCES_CHECKED:
        out["sourcesChecked"] = SOURCES_CHECKED_ON
    return out


def expansion_sources(topic):
    """Expansion topics may have 0 to 3 sources and their own sourcesNote (common practice)."""
    topic_id = topic["id"]
    links = topic.get("sources") or []
    if not isinstance(links, list):
        sys.exit(f"topic {topic_id}: bad sources list")
    note = topic.get("sourcesNote") or ""
    if len(links) == 0 and not str(note).strip():
        sys.exit(f"topic {topic_id}: no sources and no sourcesNote")
    out_links = []
    for row in links:
        label, url = row.get("label"), row.get("url")
        if not isinstance(label, str) or not label.strip() or not isinstance(url, str) or not re.fullmatch(r"https://[a-z0-9.-]+\.[a-z]{2,}/\S*", url):
            sys.exit(f"topic {topic_id}: bad source {label!r} {url!r}")
        hits = banned_in(label, LABEL_BANNED)
        if hits:
            sys.exit(f"topic {topic_id}: source label {label!r} has {hits}")
        out_links.append({"label": label, "url": url})
    if note:
        hits = banned_in(note)
        if hits:
            sys.exit(f"topic {topic_id}: sources note has {hits}")
    out = {"sources": out_links, "sourcesNote": note}
    # Older expansion dates stay in the sidecar. Spec 22 (Tim, 16 Dec 2026) puts
    # sourcesChecked on the 41 topics that had none, after those links were opened.
    checked = topic.get("sourcesChecked")
    if topic_id in SPEC22_CHECKED:
        if not isinstance(checked, str) or not re.fullmatch(r"\d{4}-\d{2}-\d{2}", checked):
            sys.exit(f"topic {topic_id}: sourcesChecked must be a date, got {checked!r}")
        out["sourcesChecked"] = checked
    return out


def sources_for(topic_id, expansion):
    if topic_id in SOURCES:
        return check_sources(topic_id)
    if topic_id in expansion:
        return expansion_sources(expansion[topic_id])
    sys.exit(f"topic {topic_id} has no sources")


def convert(starter, frequencies):
    starter = [item for item in starter if item["id"] not in MERGED]
    ids = [item["id"] for item in starter]
    known = set(ids)
    expansion = load_expansion_topics()

    topic_of = {}
    topic_name = {topic_id: name for topic_id, (name, _) in TOPICS.items()}
    topic_members = {topic_id: list(members) for topic_id, (_, members) in TOPICS.items()}
    for topic_id, (_, members) in TOPICS.items():
        for member in members:
            if member in topic_of:
                sys.exit(f"{member} is in two topics")
            topic_of[member] = topic_id

    for item in starter:
        if "topic" not in item:
            continue
        topic = item["topic"]
        if not isinstance(topic, dict) or not topic.get("id") or not topic.get("name"):
            sys.exit(f"{item['id']}: bad topic")
        tid, tname = topic["id"], topic["name"]
        if tid in topic_name and topic_name[tid] != tname:
            sys.exit(f"{item['id']}: topic {tid} name {tname!r} does not match {topic_name[tid]!r}")
        topic_name[tid] = tname
        topic_members.setdefault(tid, [])
        if item["id"] not in topic_members[tid]:
            topic_members[tid].append(item["id"])
        if item["id"] in topic_of and topic_of[item["id"]] != tid:
            sys.exit(f"{item['id']} is in two topics")
        topic_of[item["id"]] = tid

    def check_table(name, table, field):
        needed = {item["id"] for item in starter if field not in item and not (field == "every" and item.get("oneOff"))}
        missing = needed - set(table)
        extra = set(table) - known
        if missing or extra:
            sys.exit(f"{name} mismatch: missing={sorted(missing)} extra={sorted(extra)}")
    check_table("FREQUENCY", FREQUENCY, "every")
    check_table("PRIORITY", PRIORITY, "priority")
    check_table("RELATED", RELATED, "related")
    check_table("KEYWORDS", KEYWORDS, "keywords")
    missing_topic = known - set(topic_of)
    extra_topic = set(topic_of) - known
    if missing_topic or extra_topic:
        sys.exit(f"topic mismatch: missing={sorted(missing_topic)} extra={sorted(extra_topic)}")
    if not SOURCES_CHECKED <= set(topic_name):
        sys.exit(f"sourcesChecked for unknown topics: {sorted(SOURCES_CHECKED - set(topic_name))}")
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", SOURCES_CHECKED_ON):
        sys.exit(f"bad SOURCES_CHECKED_ON {SOURCES_CHECKED_ON!r}")
    if set(SOURCES) != set(TOPICS):
        sys.exit(f"sources and topics differ: {sorted(set(SOURCES) ^ set(TOPICS))}")
    # New topic ids must appear in the sidecar. A sidecar entry may also join a live
    # topic (for example smoke-alarms); live sources win in that case.
    new_topics = set(topic_name) - set(TOPICS)
    sidecar_new = set(expansion) - set(TOPICS)
    if new_topics != sidecar_new:
        sys.exit(f"expansion topics differ from sidecar: {sorted(new_topics ^ sidecar_new)}")

    def related_of(item):
        return item["related"] if "related" in item else RELATED[item["id"]]

    def keywords_of(item):
        return item["keywords"] if "keywords" in item else KEYWORDS[item["id"]]

    for item in starter:
        for other in related_of(item):
            if other not in known or other == item["id"] or other in MERGED:
                sys.exit(f"bad related {item['id']} -> {other}")
    by_id = {item["id"]: item for item in starter}
    for topic_id, members in topic_members.items():
        categories = {by_id[m]["category"] for m in members}
        if len(categories) != 1:
            sys.exit(f"topic {topic_id} spans {sorted(categories)}")
        hits = banned_in(topic_name[topic_id])
        if hits:
            sys.exit(f"topic {topic_id}: name has {hits}")
    versioned = (VERSION_2 | VERSION_3 | NEW_IN_V2 | SPEC17_CHANGED | GLOBAL_NAMES_CHANGED | SYSD_V3_CHANGED
                 | SPEC11B_CHANGED | US_PLAIN_CHANGED | DEFAULTS_16DEC)
    for item_id in versioned:
        if item_id not in known:
            sys.exit(f"unknown version entry {item_id}")
    items = []
    for item in starter:
        item_id = item["id"]
        for key in ("regions", "rulesVary", "localRules", "hiddenIn", "interval"):
            if key in item:
                sys.exit(f"{item_id}: the starter still has {key} (Spec 17 removed it)")
        one_off = bool(item.get("oneOff", False))
        if one_off:
            days_before = check_one_off(item)
            every, choices, note = None, None, None
        else:
            if "remindDaysBefore" in item:
                sys.exit(f"{item_id}: remindDaysBefore is only for one-offs")
            every, choices, note = frequency_for(item, frequencies)
        if topic_id in SOURCES:
            source_labels = [label for label, _url in SOURCES[topic_id][1]]
        else:
            source_labels = [row.get("label", "") for row in (expansion[topic_id].get("sources") or [])]
        why = check_why(item_id, item["why"], bool(item.get("health")), source_labels)
        how, safety = optional_copy(item_id, item.get("how"), item.get("safety"))
        hits = banned_in(item["title"]) + banned_in(why) + (banned_in(note) if note else [])
        if hits:
            sys.exit(f"{item_id}: text has {hits}")
        keywords = keywords_of(item)
        if any("rego" in k.split() for k in keywords):
            sys.exit(f"{item_id}: keyword uses rego")
        paid = bool(item.get("paidService", False))
        service_type = (item.get("serviceType") or None) if paid else None
        if item.get("health") and paid:
            sys.exit(f"{item_id}: health items cannot have paidService")
        if paid and not service_type:
            sys.exit(f"{item_id}: paidService needs serviceType")
        if not paid and item.get("serviceType"):
            sys.exit(f"{item_id}: serviceType set but paidService is false")
        topic_id = topic_of[item_id]
        if "preTick" in item:
            pre_tick = bool(item["preTick"])
        else:
            pre_tick = item["confidence"] != "low"
        if "needsDate" in item:
            needs_date = bool(item["needsDate"])
        else:
            needs_date = item_id in NEEDS_DATE
        if one_off:
            # Spec 11b: no every, choices or interval; due remindDaysBefore days before the date.
            repeat = {"oneOff": True, "remindDaysBefore": days_before}
        else:
            # Spec 17: the default frequency key and its choices; interval spells out `every`.
            _, n, unit = frequencies[every]
            repeat = {"every": every, "choices": choices, "interval": {"every": n, "unit": unit}}
        out = {
            "id": item_id,
            "version": item_version(item_id),
            "category": item["category"],
            "areas": item["areas"] if "areas" in item else AREAS.get(item_id, [item["category"]]),
            "topic": {"id": topic_id, "name": topic_name[topic_id]},
            "title": item["title"],
            "why": why,
            **({"how": how} if how else {}),
            **({"safety": safety} if safety else {}),
            **repeat,
            "repeatFrom": item["repeatFrom"],
            "suggestedMonth": item["suggestedMonth"],
            "suggestedTime": item["suggestedTime"],
            "alertLevel": ALERT_NAMES[item["alertLevel"]],
            "needsDate": needs_date,
            "priority": item["priority"] if "priority" in item else PRIORITY[item_id],
            # Tim, 28 Nov 2026: low-confidence items are never pre-ticked (they can be ticked by hand).
            "preTick": pre_tick,
            "related": related_of(item),
            "keywords": keywords,
            "health": item["health"],
            "link": item["link"],
            "paidService": paid,
            "serviceType": service_type,
        }
        if note:
            out["recommendNote"] = note
        items.append(out)
    # Live topics first (stable order from TOPICS), then expansion topics in sidecar order.
    topic_order = list(TOPICS) + [tid for tid in expansion if tid not in TOPICS]
    topics = [{"id": topic_id, "name": topic_name[topic_id], **sources_for(topic_id, expansion)} for topic_id in topic_order]
    return {"schema": SCHEMA, "catalogueVersion": CATALOGUE_VERSION, "topics": topics, "items": items}


def add_ordinals(catalogue, table):
    """Spec 16: writes each item's ordinal and the retired ordinals into the asset.

    Fails if an item has no ordinal, two ids share one, an ordinal is not a whole number
    of 0 or more, or a retired id has no ordinal. Ordinals are append-only (LIST-FORMAT
    section 1): never change or reuse one; a new item takes the next unused number.
    """
    ordinals = table.get("ordinals")
    if table.get("format") != 1 or not isinstance(ordinals, dict):
        sys.exit("ordinals.json: expected format 1 with an ordinals map")
    seen = {}
    for item_id, number in ordinals.items():
        if not isinstance(number, int) or isinstance(number, bool) or number < 0:
            sys.exit(f"ordinals.json: bad ordinal for {item_id}: {number!r}")
        if number in seen:
            sys.exit(f"ordinals.json: {item_id} and {seen[number]} share ordinal {number}")
        seen[number] = item_id
    retired = table.get("retired", [])
    for item_id in retired:
        if item_id not in ordinals:
            sys.exit(f"ordinals.json: retired {item_id} has no ordinal")
    for item in catalogue["items"]:
        if item["id"] not in ordinals:
            sys.exit(f"ordinals.json: {item['id']} has no ordinal")
        if item["id"] in retired:
            sys.exit(f"ordinals.json: {item['id']} is retired but still in the catalogue")
        item["ordinal"] = ordinals[item["id"]]
    catalogue["retiredOrdinals"] = sorted(ordinals[item_id] for item_id in retired)
    return catalogue


def main(argv=None):
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ordinals", default=str(ORDINALS), help="ordinals.json to read (tests use a copy)")
    parser.add_argument("--frequencies", default=str(FREQUENCIES), help="frequencies.json to read (tests use a copy)")
    parser.add_argument("--out", default=str(TARGET), help="where to write the asset (tests use a temporary file)")
    args = parser.parse_args(argv)
    starter = json.loads(SOURCE.read_text(encoding="utf-8"))
    frequencies = load_frequencies(json.loads(pathlib.Path(args.frequencies).read_text(encoding="utf-8")))
    catalogue = convert(starter, frequencies)
    catalogue = add_ordinals(catalogue, json.loads(pathlib.Path(args.ordinals).read_text(encoding="utf-8")))
    target = pathlib.Path(args.out)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(catalogue, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    items = catalogue["items"]
    print(f"{len(items)} items, {len(catalogue['topics'])} topics")
    top = sorted(items, key=lambda i: -i["priority"])[:15]
    for rank, item in enumerate(top, 1):
        print(f"{rank:2d}. {item['priority']:3d} {item['id']}: {item['title']}")


if __name__ == "__main__":
    main()
