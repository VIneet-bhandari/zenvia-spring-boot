// Keep page-specific enhancements independent of checkout and the rental calendar.
(() => {
    const menu = document.querySelector('#menu-toggle');
    const nav = document.querySelector('#primary');
    function toggle(open) {
        nav.classList.toggle('open', open);
        menu.setAttribute('aria-expanded', String(open));
    }
    menu.addEventListener('click', () => toggle(!nav.classList.contains('open')));
    nav.addEventListener('click', () => toggle(false));
    document.addEventListener('keydown', event => {
        if (event.key === 'Escape' && nav.classList.contains('open')) {
            toggle(false);
            menu.focus();
        }
    });

    const finder = document.querySelector('#finder');
    if (finder) {
        const results = document.querySelector('#results');
        const cards = Array.from(results.children);
        const place = document.querySelector('#place');
        const sort = document.querySelector('#sort');
        const matches = document.querySelector('#matches');
        const reset = document.querySelector('#clear-search');
        function filter() {
            const term = place.value.trim().toLowerCase();
            const key = sort?.value || 'name';
            let count = 0;
            cards.sort((a, b) => a.dataset[key].localeCompare(b.dataset[key], 'en-IN'));
            for (const card of cards) {
                const searchable = Object.values(card.dataset).join(' ').toLowerCase();
                card.hidden = !term.split(/\s+/).every(word => searchable.includes(word));
                if (!card.hidden) count++;
                results.append(card);
            }
            matches.hidden = !term || !cards.length;
            reset.hidden = !term;
            matches.textContent = count ? count + (count === 1 ? ' shop found' : ' shops found')
                : 'No matching shops. Try another city or shop name.';
        }
        finder.addEventListener('submit', event => {
            event.preventDefault();
            filter();
            document.querySelector('#shops').focus({preventScroll: true});
            document.querySelector('#shops').scrollIntoView();
        });
        place.addEventListener('input', filter);
        sort?.addEventListener('change', filter);
        reset.addEventListener('click', () => {
            place.value = '';
            filter();
            place.focus();
        });
        filter();
    }

    const type = document.querySelector('#vehicle-filter');
    type?.addEventListener('change', () => {
        let visible = 0;
        for (const card of document.querySelectorAll('.ride-card')) {
            card.hidden = !!type.value && type.value !== card.dataset.type;
            if (!card.hidden) visible++;
        }
        document.querySelector('#no-vehicles').hidden = visible !== 0;
    });

    // A failed upload URL should not leave a broken image icon on a listing.
    for (const image of document.querySelectorAll('main img')) {
        const fallback = () => {
            image.classList.add('missing');
            image.src = '/images/mark.svg';
        };
        if (image.complete && image.naturalWidth === 0) fallback();
        else image.addEventListener('error', fallback, {once: true});
    }
    for (const gallery of document.querySelectorAll('.gallery')) {
        const photos = Array.from(gallery.querySelectorAll('img'));
        if (photos.length < 2) continue;
        const stage = document.createElement('img');
        stage.className = 'stage';
        const thumbs = document.createElement('div');
        thumbs.className = 'thumbs';
        gallery.replaceChildren(stage, thumbs);
        function show(index) {
            const image = photos[index];
            stage.src = image.src;
            stage.alt = image.alt + ', photo ' + (index + 1);
            stage.classList.toggle('missing', image.classList.contains('missing'));
            Array.from(thumbs.children).forEach((button, i) =>
                button.setAttribute('aria-pressed', String(i === index)));
        }
        stage.addEventListener('error', () => {
            stage.classList.add('missing');
            stage.src = '/images/mark.svg';
        }, {once: true});
        photos.forEach((photo, index) => {
            const button = document.createElement('button');
            button.type = 'button';
            button.setAttribute('aria-label', 'Show photo ' + (index + 1) + ' of ' + photos.length);
            button.append(photo);
            button.addEventListener('click', () => show(index));
            thumbs.append(button);
        });
        show(0);
    }

    for (const field of document.querySelectorAll('input[type=file]')) {
        field.addEventListener('change', () => {
            const files = Array.from(field.files);
            const invalid = files.some(file => file.size > 5 * 1024 * 1024 ||
                !['image/jpeg', 'image/png'].includes(file.type));
            field.setCustomValidity(files.length > 5 || invalid ? 'Choose up to five JPEG or PNG photos of 5 MB each.' : '');
            if (!field.validity.valid) field.reportValidity();
        });
    }

    for (const form of document.querySelectorAll('form[method="post"]:not(#checkout)')) {
        form.addEventListener('submit', event => {
            if (form.getAttribute('aria-busy') === 'true') {
                event.preventDefault();
                return;
            }
            form.setAttribute('aria-busy', 'true');
        });
    }
    window.addEventListener('pageshow', () => {
        document.querySelectorAll('form[aria-busy]').forEach(form => form.removeAttribute('aria-busy'));
    });
})();
