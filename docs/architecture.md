# Architecture and data storage

ZenviaApplication starts Spring. SecurityConfig allows the homepage, registration forms, stylesheets and error dispatches. HomeController supplies the brand to templates/home.html. GlobalExceptionHandler logs unexpected controller failures and shows a generic error page.

Flyway manages schema changes under src/main/resources/db/migration. V1 establishes history without creating business tables. Add future changes in new versioned files. Hibernate validates the schema at startup.

The package root is com.zenvia.rental.

Feature packages group controllers, services, repositories, entities and DTOs under [com.zenvia.rental](../src/main/java/com/zenvia/rental). Controllers bind requests and prepare models. Services enforce ownership and business rules. Repositories query and lock records. Thymeleaf renders HTML, while JavaScript requests availability, quotes and payment orders.

See the [architecture diagram](../README.md#architecture) and [entity relationships](../README.md#database). An owner can have several historical shops but only one active shop. A booking can have multiple payment attempts. Unique constraints allow one successful payment and one confirmation job per booking. See [the migrations](../src/main/resources/db/migration) for the exact keys and indexes.

## Shop management

Restart the application using your existing database settings. Flyway V4 adds the shops table. Sign in as a shop owner and choose **Manage my shop** or open /owner/shop. Enter a six-digit Indian PIN code and a contact number of 10–15 digits with an optional leading +.

Each new shop starts in PENDING_APPROVAL. The server takes ownership from the signed-in account. ShopService locks that account while creating or deleting a shop. A unique generated column also prevents two active shops for the same owner.

To test deletion, use a sample shop. Expand **Delete shop** and confirm. The row keeps its history with a deleted_at timestamp. A replacement gets a new ID and starts pending approval.

```sql
SELECT id, owner_id, name, approval_status, deleted_at FROM zenvia.shops ORDER BY id;
```

## Shop reviews

Restart with the existing database settings to apply V5. If needed, follow [Optional local administrator](setup.md#optional-local-administrator) once. Restore your usual profiles after provisioning, including google if used.

1. As an administrator, open /admin/shops and choose a pending shop. The Approved and Rejected tabs show prior decisions for active shops.
2. Reject the sample shop with a reason. The owner can read the reason, correct the details and resubmit at /owner/shop. Resubmission clears the previous decision and increments the revision.
3. Reopen the updated submission as admin and select **Approve and publish**. The homepage and /shops/{id} now show the approved shop to visitors. A deleted or unapproved shop returns 404 at that address.

Review and deletion lock the same shop row. Each review form carries the revision that was displayed. Stale decisions cannot approve a changed submission. Only the latest decision is stored.

## Vehicles and photos

Restart the app with your usual database and login settings. Flyway V6 creates vehicles, shop_images and vehicle_images. No cloud credentials are required.

1. Sign in as a shop owner and choose **Manage my shop**. Existing shops can add photos directly. New shops need at least one photo.
2. Select **Manage vehicles** to add a bike or scooty. Use a positive engine capacity in cc and a positive daily price in INR with up to two decimal places. The registration number is stored in uppercase without spaces or hyphens and must be unique across active vehicles.
3. Choose one to five JPEG or PNG files per listing, each at most 5 MB and 16 megapixels. The first photo is the cover. Check the details before saving because vehicle editing is disabled.
4. Open the homepage as a visitor. Select an approved shop and click a vehicle name to see its details. Pending and rejected shops are private.
5. On a sample listing, choose **Remove vehicle** and confirm. Removing an entire shop also retires its vehicles. Old records and files remain stored. Public detail pages and image URLs stop working for removed listings.

ImageStorage checks the decoded format and dimensions and writes re-encoded images to the server's local disk. The default directory is .zenvia/images under the Java user home. Set ZENVIA_IMAGE_DIR to a persistent absolute directory before starting the server to override it. Back up the directory with MySQL and move the files if changing directories. MySQL holds ordered /media/ URLs. Test uploads go to target/test-uploads.

```sql
SELECT id, shop_id, name, vehicle_type, daily_price, deleted_at FROM zenvia.vehicles;
SELECT vehicle_id, display_order, image_url FROM zenvia.vehicle_images ORDER BY vehicle_id, display_order;
```

## Interface

The interface works without SMTP. Refresh the browser after restarting the application to load updated assets.

The shared header and footer live in `templates/fragments/layout.html`. The interface uses a locally hosted Bootstrap grid, Manrope font and custom CSS. See `static/css` for the asset licenses. The homepage uses an AI-generated motorcycle image. Shop and vehicle galleries use the uploaded photos.
