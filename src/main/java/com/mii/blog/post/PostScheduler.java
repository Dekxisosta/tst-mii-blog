package com.mii.blog.post;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishes the posts that are due. It acts for no user. One conditional update does it, so several
 * instances can run it at once.
 */
@Component
class PostScheduler {

  private static final Logger log = LoggerFactory.getLogger(PostScheduler.class);

  private final PostRepository posts;
  private final Clock clock;

  PostScheduler(PostRepository posts, Clock clock) {
    this.posts = posts;
    this.clock = clock;
  }

  @Scheduled(fixedDelayString = "${mii.posts.scheduler-interval:30s}")
  @Transactional
  public void publishDue() {
    int published = posts.publishDue(clock.instant());
    if (published > 0) {
      log.info("Published {} scheduled posts", published);
    }
  }
}
