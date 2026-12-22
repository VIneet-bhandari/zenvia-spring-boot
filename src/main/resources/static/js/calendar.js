const panel = document.querySelector('.rental');
const form = document.querySelector('#dates');
const start = form.elements.start;
const end = form.elements.end;
const months = document.querySelector('#months');
const estimate = document.querySelector('#estimate');
const reserve = document.querySelector('#reserve');
const reserveButton = reserve?.querySelector('button');
const base = panel.dataset.url;
const money = new Intl.NumberFormat('en-IN', {style: 'currency', currency: 'INR'});
let availability;
let requestId = 0;

// The server supplies the business date. UTC here keeps calendar arithmetic independent of the browser zone.
function shift(iso, count) {
    const day = new Date(iso + 'T00:00:00Z');
    day.setUTCDate(day.getUTCDate() + count);
    return day.toISOString().slice(0, 10);
}

function renderCalendar() {
    months.replaceChildren();
    let grid;
    for (let date = availability.today.slice(0, 8) + '01'; date <= availability.lastDate; date = shift(date, 1)) {
        const day = new Date(date + 'T00:00:00Z');
        if (day.getUTCDate() === 1) {
            const heading = document.createElement('h3');
            heading.textContent = day.toLocaleDateString('en-IN', {month: 'long', year: 'numeric', timeZone: 'UTC'});
            grid = document.createElement('div');
            grid.className = 'month';
            months.append(heading, grid);
            for (const label of ['Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa', 'Su']) {
                const text = document.createElement('small');
                text.textContent = label;
                grid.append(text);
            }
        }
        const button = document.createElement('button');
        button.type = 'button';
        button.textContent = day.getUTCDate();
        button.dataset.date = date;
        button.setAttribute('aria-label', date);
        if (day.getUTCDate() === 1) button.style.gridColumnStart = (day.getUTCDay() + 6) % 7 + 1;
        button.disabled = date < availability.today || availability.unavailable.includes(date);
        button.addEventListener('click', () => {
            if (!start.value || end.value || date < start.value) {
                start.value = date;
                end.value = '';
            } else {
                end.value = date;
            }
            update();
        });
        grid.append(button);
    }
}

function message(text, error = false) {
    estimate.textContent = text;
    estimate.classList.toggle('error', error);
}

async function update() {
    if (reserveButton) reserveButton.disabled = true;
    const current = ++requestId;
    const first = start.value;
    const last = end.value;
    if (availability) {
        const blocked = availability.unavailable.find(date => date >= first);
        end.min = first || availability.today;
        end.max = first ? [availability.lastDate, shift(first, availability.maxDays - 1),
            blocked ? shift(blocked, -1) : availability.lastDate].sort()[0] : availability.lastDate;
        const invalid = first && (first < availability.today || first > availability.lastDate ||
            availability.unavailable.includes(first) || (last && (last < first || last > end.max)));
        for (const button of months.querySelectorAll('button')) {
            const day = button.dataset.date;
            const outside = first && !last && day > end.max;
            button.disabled = day < availability.today || availability.unavailable.includes(day) || Boolean(outside);
            button.setAttribute('aria-pressed', String(!invalid && !!first && day >= first && day <= (last || first)));
        }
        if (invalid) return message('Choose up to 14 consecutive available days within the rental window.', true);
    }
    if (!first || !last) return message(first ? 'Choose a return date.' : 'Choose a pickup date.');
    message('Checking availability…');
    try {
        const response = await fetch(base + '/quote?' + new URLSearchParams({start: first, end: last}));
        if (current !== requestId) return;
        if (!response.ok) {
            message(response.status === 409 ? 'Dates just became unavailable. Refresh the calendar.' :
                'Unable to quote these dates. Check the dates and refresh the page.', true);
            return;
        }
        const quote = await response.json();
        if (current === requestId) {
            if (reserve && start.value === first && end.value === last) {
                reserve.elements.start.value = first;
                reserve.elements.end.value = last;
                reserveButton.disabled = false;
            }
            message(quote.totalDays + (quote.totalDays === 1 ? ' day × ' : ' days × ') +
                money.format(quote.dailyPrice) + ' = ' + money.format(quote.totalAmount));
        }
    } catch {
        if (current === requestId) message('Price check failed. Please try again.', true);
    }
}

form.addEventListener('input', () => {
    requestId++;
    if (reserveButton) reserveButton.disabled = true;
});
reserve?.addEventListener('submit', () => { reserveButton.disabled = true; });
form.addEventListener('change', update);
form.addEventListener('submit', event => {
    event.preventDefault();
    update();
});
form.addEventListener('reset', () => setTimeout(update, 0));

async function loadCalendar() {
    try {
        const response = await fetch(base + '/availability');
        if (!response.ok) throw new Error();
        availability = await response.json();
        start.min = availability.today;
        start.max = availability.lastDate;
        renderCalendar();
        update();
    } catch {
        months.textContent = 'Calendar unavailable. Enter dates below to check the price.';
    }
}

loadCalendar();
