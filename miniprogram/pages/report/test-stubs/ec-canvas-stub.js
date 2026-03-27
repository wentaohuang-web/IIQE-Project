Component({
  properties: {
    canvasId: {
      type: String,
      value: ''
    },
    ec: {
      type: Object,
      value: null
    }
  },
  methods: {
    init(callback) {
      if (typeof callback === 'function') {
        return callback({}, 300, 160, 1);
      }
      return null;
    }
  }
});