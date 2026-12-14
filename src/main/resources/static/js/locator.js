(function () {
  const form = document.getElementById('locator-form');
  const radios = form.querySelectorAll('input[name="format"]');
  const text = form.querySelector('textarea[name="text"]');
  function sync(radio) {
    form.querySelector('.own-packages').hidden = radio.dataset.own !== 'true';
    form.querySelector('.sample-btn').hidden = radio.dataset.sample !== 'true';
    document.querySelectorAll('.format-desc').forEach(p => p.hidden = p.dataset.format !== radio.value);
  }
  radios.forEach(r => r.addEventListener('change', () => {
    sync(r);
    // 已經有分析結果時，切換格式就直接用同一份 log 重新分析
    if (form.dataset.hasResult === 'true' && text.value.trim() !== '') {
      form.requestSubmit();
    }
  }));
  // 分析完直接捲到結果
  const result = document.getElementById('result');
  if (result) {
    result.scrollIntoView();
  }
  // 檔案超過上限時先在瀏覽器擋下，不用等上傳完才知道
  const file = form.querySelector('input[type="file"]');
  const tooLarge = document.createElement('div');
  tooLarge.className = 'errors-box';
  tooLarge.hidden = true;
  tooLarge.textContent = '檔案超過 10 MB 上限。請先用 grep 或 tail 擷取需要的時段再上傳。';
  form.prepend(tooLarge);
  form.addEventListener('submit', e => {
    const f = file.files[0];
    tooLarge.hidden = !(f && f.size > Number(form.dataset.maxBytes));
    if (!tooLarge.hidden) {
      e.preventDefault();
    }
  });
  document.querySelectorAll('.switch-btn').forEach(b => b.addEventListener('click', () => {
    const r = form.querySelector('input[name="format"][value="' + b.dataset.switch + '"]');
    r.checked = true;
    sync(r);
    form.requestSubmit();
  }));
})();
