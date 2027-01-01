package com.jjoaooliveira.shortener.click.usecase;

import org.springframework.stereotype.Component;

import com.jjoaooliveira.shortener.click.domain.ClickFactory;
import com.jjoaooliveira.shortener.click.domain.Clicks;
import com.jjoaooliveira.shortener.resource.usecase.ResourceAccessed;
import com.jjoaooliveira.shortener.resource.usecase.ShortLinkProperties;

@Component
public class RecordClick {
    private final Clicks clicks;
    private final String ownHost;

    public RecordClick(Clicks clicks, ShortLinkProperties shortLinkProperties) {
        this.clicks = clicks;
        this.ownHost = shortLinkProperties.baseUrl().getHost();
    }

    /** Fails when the link was deleted in the meantime, as the click would belong to nothing. */
    public void execute(final ResourceAccessed access) {
        clicks.save(ClickFactory.makeClick(
            access.resourceId(), access.accessedAt(), access.referrer(), access.userAgent(), ownHost));
    }
}
