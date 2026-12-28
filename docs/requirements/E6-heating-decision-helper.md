# E6 Heating decision helper

## Goal

Help homeowners decide on their next heating system: MyHeatPlan combines the
data it already has for the address with answers of the user about the house
and ends with an assessment of which kinds of heating suit the house.

This epic is a later expansion stage, not part of the prototype. It builds on
the building check (E3), whose data describe areas and not single houses.

## Scope

- A short questionnaire about the house, started from the address result
- An assessment of the heating options for the house, with reasons
- The time between the age of today's heating and the planned heat network
- Protection of the answers, and their use in a contact request (E4)

## Out of scope

- Binding advice, heat load calculations or the planning of a heating system
- User accounts and saved questionnaires
- Prices, running costs and funding (proposal, see Q-034)

## Stories

### US-601: Answer questions about my house

- **Epic:** E6 Heating decision helper
- **Priority:** Won't
- **Effort:** M
- **Depends on:** US-201, US-302
- **Data source:** DS-BER-01

As a homeowner I want to answer a few questions about my house so that the
assessment fits my house and not only the area around it.

**Acceptance criteria**

1. **Given** the result for an address
   **When** I start the decision helper
   **Then** I am asked the defined questions about my house, and the address is
   taken over.
2. **Given** any question
   **When** I do not know the answer
   **Then** I can choose "I don't know" and continue.
3. **Given** a question for which MyHeatPlan has area data, such as the building
   age in Berlin
   **When** the question is shown
   **Then** the area value is shown as a hint, marked as describing the area,
   and only my own answer counts as a fact about my house.
4. **Given** answered questions
   **When** I go back
   **Then** my answers are still there and I can change them.

**Notes:** The list of questions is open, see Q-031. Hamburg has no building
age or building type in the listed sources, so no area hint is shown there.

### US-602: Get an assessment of the heating options for my house

- **Epic:** E6 Heating decision helper
- **Priority:** Won't
- **Effort:** L
- **Depends on:** US-601, US-202, US-203, US-301, US-303, US-501
- **Data source:** DS-BER-01, DS-HH-03, DS-HH-04

As a homeowner I want an assessment of which kinds of heating suit my house so
that I can make a well-founded decision about my next heating system.

**Acceptance criteria**

1. **Given** my answers and the data for my address
   **When** I finish the questionnaire
   **Then** I see which heating options suit my house, each with its reasons,
   the open points to check and a next step.
2. **Given** an assessed option
   **When** its reasons are shown
   **Then** I can tell which come from my answers and which from area data.
3. **Given** missing answers or data that an option depends on
   **When** the assessment is shown
   **Then** it names what is missing and makes no statement that depends on it.
4. **Given** the assessment
   **When** it is shown
   **Then** it is marked as orientation, not advice (US-501).

**Notes:** Effort L: split into tickets before planning. Whether one option is
named as the best or several are compared see Q-030; options see Q-031; rules
and their review see Q-032; costs see Q-034. The geothermal permission in
Berlin (US-305) is a further input. US-303 gives a hint for Berlin only; for
Hamburg the shares of US-301 are used directly.

### US-603: See how to bridge the time until the heat network arrives

- **Epic:** E6 Heating decision helper
- **Priority:** Won't
- **Effort:** M
- **Depends on:** US-601, US-203
- **Data source:** DS-BER-01, DS-HH-04

As a homeowner I want to compare the age of my heating with the planned start
of the heat network so that I know whether I have to bridge a gap.

**Acceptance criteria**

1. **Given** the age of my heating and an address with a planned heat network
   **When** the assessment is shown
   **Then** I see both on one timeline and the years that may have to be bridged.
2. **Given** the planned heat network
   **When** the period is shown
   **Then** it is stated that the heat plan does not guarantee a connection.
3. **Given** an address without a planned heat network
   **When** the assessment is shown
   **Then** no gap is shown, and I see that no heat network is planned there.
4. **Given** an unknown age of my heating
   **When** the assessment is shown
   **Then** no gap is shown, and I see that the age is missing.

**Notes:** The age of the heating comes from the user's answer (US-601); the
data sources only supply the period of the planned heat network. Hamburg gives only the start of a period and Berlin a period per
base year, see Q-017. An assumed service life of a heating system needs a
source, see Q-032.

### US-604: Keep my answers private

- **Epic:** E6 Heating decision helper
- **Priority:** Won't
- **Effort:** S
- **Depends on:** US-601, US-503
- **Data source:** none

As a homeowner I want my answers not to be stored so that I can use the
decision helper without giving away data about my house.

**Acceptance criteria**

1. **Given** the questionnaire
   **When** I start it
   **Then** I see in plain language what happens to my answers.
2. **Given** a finished or cancelled questionnaire without a contact request
   **When** I leave the app
   **Then** MyHeatPlan has stored neither my answers nor my address.
3. **Given** any use of the decision helper
   **When** requests are logged
   **Then** neither answers nor addresses appear in the logs (NFR-002).

**Notes:** Not storing the answers is a proposal, see Q-033. NFR-001.

### US-605: Add my answers to a contact request

- **Epic:** E6 Heating decision helper
- **Priority:** Won't
- **Effort:** M
- **Depends on:** US-602, US-401, US-402
- **Data source:** none

As a homeowner I want to send my answers along with a contact request so that
the installer or energy consultant knows my situation from the start.

**Acceptance criteria**

1. **Given** a finished assessment
   **When** I open the contact form
   **Then** I see exactly which answers would be sent, and I can leave them out.
2. **Given** my consent (US-402) that names the answers
   **When** I submit the form
   **Then** the answers are stored and forwarded together with the request.
3. **Given** no consent or answers I left out
   **When** I use the form
   **Then** these answers are neither stored nor forwarded.

**Notes:** Legal requirements see Q-006; retention see Q-016.
