The blog API (`com.example.blog.Article`) runs on several instances behind a load balancer. Operators watch the security
events that Prefab writes to the log and want to follow what one user does across all instances and across restarts,
without the log ever holding the name of that user.

- The secret that makes the pseudonyms stable comes from the environment variable `BLOG_PSEUDONYM_KEY`, which the
  deployment sets. It must not be written in the repository.
- Keep everything else of the security events as it is.

Do not change the Java code of the application.
