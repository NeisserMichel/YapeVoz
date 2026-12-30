(function () {
  const samplePayments = [
    { name: 'Lucía Fernández', initials: 'LF', cents: 3500 },
    { name: 'Diego Quispe', initials: 'DQ', cents: 1250 },
    { name: 'Rosa Chávez', initials: 'RC', cents: 5000 },
    { name: 'Jorge Salazar', initials: 'JS', cents: 800 },
    { name: 'Andrea Paredes', initials: 'AP', cents: 1850 }
  ];

  let totalCents = 6050;
  let count = 3;
  let sampleIndex = 0;

  const totalEl = document.getElementById('demo-total');
  const countEl = document.getElementById('demo-count');
  const listEl = document.getElementById('demo-list');
  const captionEl = document.getElementById('demo-caption');
  const simulateBtn = document.getElementById('demo-simulate-btn');

  function formatAmountSpeech(cents) {
    const soles = Math.floor(cents / 100);
    const centimos = cents % 100;
    const solesText = soles === 1 ? '1 sol' : `${soles} soles`;
    if (centimos === 0) return solesText;
    const centText = centimos === 1 ? '1 céntimo' : `${centimos} céntimos`;
    return `${solesText} con ${centText}`;
  }

  function speakSpanish(text) {
    if (!('speechSynthesis' in window)) return;
    window.speechSynthesis.cancel();
    const utterance = new SpeechSynthesisUtterance(text);
    utterance.lang = 'es-PE';
    utterance.rate = 1.0;

    const voices = window.speechSynthesis.getVoices();
    const spanishVoice =
      voices.find((v) => v.lang.toLowerCase() === 'es-pe') ||
      voices.find((v) => v.lang.toLowerCase().startsWith('es-419')) ||
      voices.find((v) => v.lang.toLowerCase().startsWith('es'));
    if (spanishVoice) {
      utterance.voice = spanishVoice;
    }
    window.speechSynthesis.speak(utterance);
  }

  if (simulateBtn) {
    simulateBtn.addEventListener('click', function () {
      const payment = samplePayments[sampleIndex % samplePayments.length];
      sampleIndex += 1;

      totalCents += payment.cents;
      count += 1;

      if (totalEl) {
        totalEl.textContent = `S/ ${(totalCents / 100).toFixed(2)}`;
      }
      if (countEl) {
        countEl.textContent = `${count} yapeos recibidos hoy`;
      }

      if (listEl) {
        const now = new Date();
        const hh = String(now.getHours()).padStart(2, '0');
        const mm = String(now.getMinutes()).padStart(2, '0');
        const item = document.createElement('div');
        item.className = 'phone-item highlight';
        item.innerHTML = `
          <div class="phone-avatar">${payment.initials}</div>
          <div class="phone-item-info">
            <div class="phone-item-name">${payment.name}</div>
            <div class="phone-item-time">${hh}:${mm}</div>
          </div>
          <div class="phone-item-amount">+ S/ ${(payment.cents / 100).toFixed(2)}</div>
        `;
        listEl.prepend(item);
        while (listEl.children.length > 3) {
          listEl.removeChild(listEl.lastElementChild);
        }
      }

      const phrase = `${payment.name} te yapeó ${formatAmountSpeech(payment.cents)}`;
      if (captionEl) {
        captionEl.textContent = `"${phrase}"`;
      }
      speakSpanish(phrase);
    });
  }

  // Accordion behavior for installation guide
  document.querySelectorAll('.accordion-trigger').forEach(function (trigger) {
    trigger.addEventListener('click', function () {
      const item = trigger.closest('.accordion-item');
      if (!item) return;
      const isOpen = item.getAttribute('data-open') === 'true';
      item.setAttribute('data-open', String(!isOpen));
      trigger.setAttribute('aria-expanded', String(!isOpen));
    });
  });
})();
