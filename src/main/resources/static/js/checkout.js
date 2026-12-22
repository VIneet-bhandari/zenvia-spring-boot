const checkout = document.querySelector('#checkout');
const button = checkout.querySelector('button');
const notice = document.querySelector('#payment-notice');

async function submitPayment(action, fields = {}) {
    const data = new URLSearchParams(new FormData(checkout));
    for (const [key, value] of Object.entries(fields)) data.set(key, value);
    const response = await fetch(action, {method: 'POST', body: data, redirect: 'error'});
    if (!response.ok) {
        const problem = await response.json().catch(() => null);
        const messages = {
            gateway_auth: 'Razorpay rejected the test credentials. Check the matching test key ID and secret.',
            gateway_denied: 'Razorpay denied access. Check the test account permissions.',
            gateway_busy: 'Razorpay is rate limiting requests. Wait before retrying.',
            gateway_connection: 'The server could not connect to Razorpay. Check the server network.',
            gateway_rejected: 'Razorpay rejected the order request. Check the test account and order details.',
            403: 'Access denied. Refresh the page and check your sign-in.',
            409: 'The reservation is no longer payable or an order is pending. Check again in 30 seconds.',
            502: 'The server could not validate the Razorpay order.'
        };
        throw Object.assign(new Error('Payment request failed'), {
            checkoutMessage: messages[problem?.code] || messages[response.status] || 'Payment request failed (HTTP ' + response.status + ').'
        });
    }
    return response;
}

checkout.addEventListener('submit', async event => {
    event.preventDefault();
    button.disabled = true;
    notice.textContent = 'Preparing test checkout…';
    try {
        if (!window.Razorpay) {
            notice.textContent = 'The Razorpay script did not load. Check your browser settings and reload.';
            button.disabled = false;
            return;
        }
        const response = await submitPayment(checkout.action);
        const order = await response.json();
        const dialog = new Razorpay({
            key: order.keyId,
            order_id: order.orderId,
            amount: order.amount,
            currency: order.currency,
            name: 'Zenvia',
            description: 'Vehicle rental · Test payment',
            retry: {enabled: false},
            modal: {ondismiss: () => location.reload()},
            handler: async result => {
                notice.textContent = 'Checking payment with Razorpay…';
                try {
                    await submitPayment(checkout.dataset.verify, {
                        paymentId: result.razorpay_payment_id,
                        signature: result.razorpay_signature
                    });
                    location.reload();
                } catch {
                    notice.textContent = 'Verification is incomplete. Reload and check payment status before trying again.';
                }
            }
        });
        dialog.on('payment.failed', () => {
            // Look up the stored order on the server instead of trusting the browser's failure event.
            checkout.action = checkout.dataset.refresh;
            checkout.submit();
        });
        notice.textContent = '';
        dialog.open();
    } catch (error) {
        notice.textContent = (error.checkoutMessage || 'Unable to open checkout.') +
            ' Refresh your reservation and check payment status before retrying.';
        button.disabled = false;
    }
});
