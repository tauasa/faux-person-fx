package org.tauasa.faux.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.tauasa.faux.model.Company;
import org.tauasa.faux.model.Name;
import org.tauasa.faux.model.Person;
import org.tauasa.faux.model.Region;

class FauxServiceTest {

    private final FauxService service = new FauxService(new FauxFxProperties(100, 1000));

    @Test
    void sameSeedGivesSameRowsForEachKind() {
        GenerateRequest request = new GenerateRequest(50, null, 42L, false);
        assertEquals(service.names(request), service.names(request));
        assertEquals(service.companies(request), service.companies(request));
        assertEquals(service.people(request), service.people(request));
        assertEquals(42L, service.people(request).seed());
    }

    /** Hired people are the same people, each working for the one company, with their email at its domain. */
    @Test
    void hireGivesEveryoneTheSameEmployer() {
        GenerateRequest request = new GenerateRequest(40, Region.JPN, 9L, false);
        Company acme = service.companies(new GenerateRequest(1, null, 3L, false)).rows().get(0);
        Generated<Person> own = service.people(request);
        Generated<Person> hired = service.hire(request, acme);
        assertEquals(own.seed(), hired.seed());
        assertEquals(own.rows().size(), hired.rows().size());
        for (int i = 0; i < own.rows().size(); i++) {
            Person before = own.rows().get(i);
            Person after = hired.rows().get(i);
            assertEquals(acme, after.employer());
            assertEquals(before.name(), after.name());
            assertEquals(before.address(), after.address());
            assertEquals(before.phone(), after.phone());
            assertEquals(before.jobTitle(), after.jobTitle());
            assertEquals(before.email().substring(0, before.email().indexOf('@')) + "@" + acme.domain(),
                    after.email());
        }
    }

    /** Every company once, in faux-person-web's order for the seed: all() shuffled by java.util.Random. */
    @Test
    void companiesAreEveryCompanyInTheSeedsOrder() {
        List<Company> all = org.tauasa.faux.CompanyGenerator.builder().realCompanies(false).build().all();
        List<Company> expected = new java.util.ArrayList<>(all);
        java.util.Collections.shuffle(expected, new java.util.Random(12L));
        Generated<Company> shown = service.companies(new GenerateRequest(5, Region.JPN, 12L, false));
        assertEquals(expected, shown.rows());
        assertEquals(12L, shown.seed());
        assertNotEquals(shown.rows(), service.companies(new GenerateRequest(5, null, 13L, false)).rows());
        assertTrue(all.size() > 5000, "expected every company, got " + all.size());
    }

    /** The name filter keeps companies whose name starts with it, in any case, in the same order. */
    @Test
    void theNameFilterKeepsNamesStartingWithIt() {
        List<Company> every = service.companies(new GenerateRequest(1, null, 12L, false)).rows();
        List<Company> ora = service.companies(new GenerateRequest(1, null, 12L, false, "  oRa ")).rows();
        assertEquals(every.stream().filter(c -> c.name().toLowerCase().startsWith("ora")).toList(), ora);
        assertTrue(!ora.isEmpty(), "no company starts with Ora");
        assertEquals(List.of(), service.companies(new GenerateRequest(1, null, 12L, false, "zzzzqx")).rows());
    }

    @Test
    void aBlankNameIsNoFilterAndALongOneIsRefused() {
        assertEquals(null, new GenerateRequest(1, null, 1L, false, "   ").name());
        assertEquals("Ora", new GenerateRequest(1, null, 1L, false, " Ora ").name());
        assertThrows(IllegalArgumentException.class,
                () -> new GenerateRequest(1, null, 1L, false, "x".repeat(GenerateRequest.MAX_NAME + 1)));
    }

    @Test
    void emailAtKeepsTheLocalPart() {
        assertEquals("jo.lee12@hartwall.example", FauxService.emailAt("jo.lee12@acme.example", "hartwall.example"));
    }

    @Test
    void differentSeedsGiveDifferentRows() {
        assertNotEquals(
                service.people(new GenerateRequest(20, null, 1L, false)).rows(),
                service.people(new GenerateRequest(20, null, 2L, false)).rows());
    }

    @Test
    void randomSeedIsReportedAndReplays() {
        Generated<Person> first = service.people(new GenerateRequest(30, null, null, false));
        Generated<Person> replay = service.people(new GenerateRequest(30, null, first.seed(), false));
        assertEquals(first.rows(), replay.rows());

        Generated<Name> names = service.names(new GenerateRequest(30, null, null, false));
        assertEquals(names.rows(), service.names(new GenerateRequest(30, null, names.seed(), false)).rows());
    }

    @Test
    void countIsHonored() {
        assertEquals(1, service.names(new GenerateRequest(1, null, 7L, false)).rows().size());
        assertEquals(1000, service.people(new GenerateRequest(1000, null, 7L, false)).rows().size());
    }

    @Test
    void countAboveTheMaximumIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> service.people(new GenerateRequest(1001, null, 7L, false)));
        assertThrows(IllegalArgumentException.class, () -> new GenerateRequest(0, null, 7L, false));
    }

    @Test
    void regionIsHonoredForPeople() {
        List<Person> people = service.people(new GenerateRequest(200, Region.JPN, 3L, false)).rows();
        assertTrue(people.stream().allMatch(p -> p.region() == Region.JPN));
    }

    @Test
    void mixedRegionDrawsFromSeveral() {
        long regions = service.people(new GenerateRequest(500, null, 3L, false)).rows().stream()
                .map(Person::region).distinct().count();
        assertTrue(regions > 1, "mixed gave only one region");
    }

    @Test
    void regionChangesNames() {
        assertNotEquals(
                service.names(new GenerateRequest(50, Region.JPN, 9L, false)).rows(),
                service.names(new GenerateRequest(50, Region.BRA, 9L, false)).rows());
    }

    @Test
    void companiesAreFauxUnlessRealIsAsked() {
        List<Company> faux = service.companies(new GenerateRequest(100, null, 5L, false)).rows();
        assertTrue(faux.stream().allMatch(c -> c.domain().endsWith(".example") && c.name().endsWith("[faux]")));

        List<Person> fauxPeople = service.people(new GenerateRequest(100, null, 5L, false)).rows();
        assertTrue(fauxPeople.stream().allMatch(p -> p.employer().domain().endsWith(".example")));

        List<Company> real = service.companies(new GenerateRequest(100, null, 5L, true)).rows();
        assertTrue(real.stream().noneMatch(c -> c.domain().endsWith(".example")));
    }

    @Test
    void venuesAreEveryVenueInTheSeedsOrderFilteredByName() {
        List<org.tauasa.faux.model.Venue> every = service.venues(new GenerateRequest(1, null, 12L, false)).rows();
        assertTrue(every.size() >= 10_000, "every venue: " + every.size());
        assertEquals(every, service.venues(new GenerateRequest(5, Region.JPN, 12L, false)).rows(),
                "count and region don't apply");
        assertNotEquals(every, service.venues(new GenerateRequest(1, null, 13L, false)).rows());
        assertTrue(every.stream().allMatch(v -> v.name().endsWith(" [faux]")), "marked unless real");
        List<org.tauasa.faux.model.Venue> real = service.venues(new GenerateRequest(1, null, 12L, true, "madison"))
                .rows();
        assertTrue(real.stream().anyMatch(v -> v.name().equals("Madison Square Garden")), real.toString());
        assertTrue(real.stream().allMatch(v -> v.name().toLowerCase().startsWith("madison")));
    }
}
