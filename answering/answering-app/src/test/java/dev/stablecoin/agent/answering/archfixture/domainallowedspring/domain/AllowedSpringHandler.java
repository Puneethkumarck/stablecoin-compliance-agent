package dev.stablecoin.agent.answering.archfixture.domainallowedspring.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Uses only the Spring packages the domain may use, so the allowlist reports nothing. */
@Service
public class AllowedSpringHandler {

    @Transactional(readOnly = true)
    public Page<String> find(Pageable pageable) {
        return Page.empty(pageable);
    }
}
