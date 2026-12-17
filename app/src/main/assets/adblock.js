(function () {
    'use strict';
    if (window.__wxllqAdFilter) return;
    window.__wxllqAdFilter = true;

    var selectorList = [
        'ins.adsbygoogle', '.adsbygoogle', '[data-ad-client]', '[data-ad-slot]',
        '[data-google-query-id]', '#tads', '#tadsb', '.commercial-unit-desktop-rhs',
        '.ad-container', '.ad-wrapper', '.ad-banner', '.ad-slot', '.advertisement',
        '.advertising', '.sponsored-content', '.sponsored-post', '.sponsored-card',
        'iframe[src*="doubleclick.net"]', 'iframe[src*="googlesyndication.com"]',
        'iframe[src*="adnxs.com"]', 'iframe[src*="taboola.com"]', 'iframe[src*="outbrain.com"]',
        '.ytp-ad-module', '.video-ads', '.ytp-ad-overlay-container', '#player-ads',
        'ytd-display-ad-renderer', 'ytd-promoted-sparkles-web-renderer',
        'ytd-promoted-video-renderer', 'ytd-action-companion-ad-renderer',
        '[aria-label="Advertisement"]', '[aria-label="Sponsored"]'
    ];
    var viaSelectors = window.__wxllqViaSelectors || [];
    for (var v = 0; v < viaSelectors.length; v++) if (viaSelectors[v]) selectorList.push(viaSelectors[v]);
    var selectors = selectorList.join(',');
    var scanSelectors = selectors + ',[id^="google_ads"],[id*="-ad-"],[id*="_ad_"],' +
        '[id*="ad-slot"],[id*="ad-banner"],[class*="adsbygoogle"],' +
        '[class*="ad-container"],[class*="ad-banner"]';
    var adToken = /(?:^|[\s_-])(?:ad|ads|advert|advertisement|advertising|sponsor|sponsored)(?:[\s_-]|$)/i;
    var adPlacement = /(?:banner|slot|unit|box|container|wrapper|placeholder|sidebar|promo|advert|sponsor|sticky|billboard|interstitial)/i;
    var simpleAd = /^(?:ad|ads|advertisement|sponsored|sponsor)$/i;
    var root = document.documentElement;

    function hide(node) {
        if (!node || node.nodeType !== 1) return;
        if (node === root || node === document.body || node === document.head) return;
        if (node.parentNode) node.parentNode.removeChild(node);
    }

    function isAdLabel(value) {
        if (!value || value.length > 180) return false;
        var text = value.trim();
        return simpleAd.test(text) || /^adsbygoogle\b/i.test(text) ||
            (adToken.test(text) && adPlacement.test(text));
    }

    function isAdNode(node) {
        if (!node || node.nodeType !== 1) return false;
        try { if (node.matches(selectors)) return true; } catch (ignored) {}
        var id = node.id || '';
        var classes = typeof node.className === 'string' ? node.className : '';
        var label = node.getAttribute('aria-label') || '';
        return isAdLabel(id) || isAdLabel(classes) || isAdLabel(label) ||
            /^google_ads(?:_|$)/i.test(id) || /^adsbygoogle\b/i.test(classes);
    }

    function scan(scope) {
        if (!scope || scope.nodeType !== 1) return;
        if (isAdNode(scope)) hide(scope);
        var nodes;
        try { nodes = scope.querySelectorAll(scanSelectors); }
        catch (ignored) { return; }
        for (var i = 0; i < nodes.length; i++) if (isAdNode(nodes[i])) hide(nodes[i]);
    }

    if (!root) return;
    var style = document.createElement('style');
    style.type = 'text/css';
    style.textContent = selectors + '{display:none !important}';
    (document.head || root).appendChild(style);
    scan(root);

    if (window.MutationObserver) {
        var pending = [];
        var queued = false;
        function queue(node) {
            if (!node || node.nodeType !== 1) return;
            for (var i = 0; i < pending.length; i++) {
                if (pending[i] === node || (pending[i].contains && pending[i].contains(node))) return;
            }
            for (var j = pending.length - 1; j >= 0; j--) {
                if (node.contains && node.contains(pending[j])) pending.splice(j, 1);
            }
            pending.push(node);
            if (pending.length > 80) pending = [root];
        }
        new MutationObserver(function (changes) {
            for (var i = 0; i < changes.length; i++) {
                var list = changes[i].addedNodes;
                for (var j = 0; j < list.length; j++) queue(list[j]);
            }
            if (queued || !pending.length) return;
            queued = true;
            window.setTimeout(function () {
                queued = false;
                var batch = pending;
                pending = [];
                for (var k = 0; k < batch.length; k++) scan(batch[k]);
            }, 400);
        }).observe(root, { childList: true, subtree: true });
    }
}());
