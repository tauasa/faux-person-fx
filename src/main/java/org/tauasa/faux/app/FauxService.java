package org.tauasa.faux.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Service;
import org.tauasa.faux.CompanyGenerator;
import org.tauasa.faux.NameGenerator;
import org.tauasa.faux.PersonGenerator;
import org.tauasa.faux.model.Company;
import org.tauasa.faux.model.Name;
import org.tauasa.faux.model.Person;

/** Turns a {@link GenerateRequest} into rows, through faux-person. */
@Service
public class FauxService {

    private final FauxFxProperties properties;

    public FauxService(FauxFxProperties properties) {
        this.properties = properties;
    }

    /** Generates names. The request's real-companies switch doesn't apply. */
    public Generated<Name> names(GenerateRequest request) {
        checkCount(request);
        NameGenerator.Builder builder = NameGenerator.builder().region(request.region());
        if (request.seed() != null) {
            builder.seed(request.seed());
        }
        NameGenerator generator = builder.build();
        return new Generated<>(generator.next(request.count()), generator.seed());
    }

    /**
     * Every company faux-person has, once each, in an order the seed decides,
     * keeping those whose name starts with the request's name, in any case. The
     * order is faux-person-web's for the same seed: {@code CompanyGenerator.all()}
     * shuffled by {@code java.util.Random}, whose sequence its specification
     * fixes. The request's count and region don't apply.
     */
    public Generated<Company> companies(GenerateRequest request) {
        long seed = request.seed() != null ? request.seed() : ThreadLocalRandom.current().nextLong();
        List<Company> shuffled = new ArrayList<>(allCompanies(request.realCompanies()));
        Collections.shuffle(shuffled, new Random(seed));
        String name = request.name();
        if (name != null) {
            shuffled.removeIf(c -> !c.name().regionMatches(true, 0, name, 0, name.length()));
        }
        return new Generated<>(shuffled, seed);
    }

    /** Every company once, in faux-person's order, marked unless {@code real}. Made once each way. */
    private List<Company> allCompanies(boolean real) {
        synchronized (this) {
            if (real) {
                if (realCompanies == null) {
                    realCompanies = CompanyGenerator.builder().realCompanies(true).build().all();
                }
                return realCompanies;
            }
            if (markedCompanies == null) {
                markedCompanies = CompanyGenerator.builder().realCompanies(false).build().all();
            }
            return markedCompanies;
        }
    }

    private List<Company> realCompanies;
    private List<Company> markedCompanies;

    /** Generates people. */
    public Generated<Person> people(GenerateRequest request) {
        checkCount(request);
        PersonGenerator.Builder builder = PersonGenerator.builder()
                .region(request.region())
                .realCompanies(request.realCompanies());
        if (request.seed() != null) {
            builder.seed(request.seed());
        }
        PersonGenerator generator = builder.build();
        return new Generated<>(generator.next(request.count()), generator.seed());
    }

    /**
     * Generates people who all work for one company: the people
     * {@link #people(GenerateRequest)} makes for this request, each given this
     * employer. faux-person can't set a person's employer, so each keeps
     * everything else, and their email moves to the company's domain, as
     * faux-person makes it from the employer's. faux-person-web does the same.
     */
    public Generated<Person> hire(GenerateRequest request, Company employer) {
        Generated<Person> people = people(request);
        return new Generated<>(people.rows().stream().map(p -> new Person(p.name(), p.gender(), p.region(),
                p.dateOfBirth(), emailAt(p.email(), employer.domain()), p.phone(), p.address(), employer, p.jobTitle()))
                .toList(), people.seed());
    }

    /** {@code jo.lee12@acme.example} at {@code hartwall.example}: {@code jo.lee12@hartwall.example}. */
    static String emailAt(String email, String domain) {
        return email.substring(0, email.lastIndexOf('@') + 1) + domain;
    }

    /**
     * Makes one of each kind, so faux-person reads its data files now rather
     * than on the first Generate.
     */
    public void warmUp() {
        GenerateRequest one = new GenerateRequest(1, null, 0L, false);
        names(one);
        companies(one);
        people(one);
    }

    /** The most rows one request may ask for. */
    public int maxCount() {
        return properties.maxCount();
    }

    private void checkCount(GenerateRequest request) {
        if (request.count() > properties.maxCount()) {
            throw new IllegalArgumentException(
                    "count must be at most " + properties.maxCount() + ": " + request.count());
        }
    }
}
